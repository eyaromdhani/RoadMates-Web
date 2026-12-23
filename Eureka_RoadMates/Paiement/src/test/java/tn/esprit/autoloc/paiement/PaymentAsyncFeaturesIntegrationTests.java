package tn.esprit.autoloc.paiement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.autoloc.paiement.client.AvisClient;
import tn.esprit.autoloc.paiement.client.IncidentsClient;
import tn.esprit.autoloc.paiement.config.RabbitMQConfig;
import tn.esprit.autoloc.paiement.entity.Payment;
import tn.esprit.autoloc.paiement.entity.PaymentStatus;
import tn.esprit.autoloc.paiement.messaging.consumer.PaymentEventConsumer;
import tn.esprit.autoloc.paiement.messaging.event.*;
import tn.esprit.autoloc.paiement.repository.PaymentRepository;
import tn.esprit.autoloc.paiement.repository.ProcessedEventRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentAsyncFeaturesIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentEventConsumer consumer;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @MockitoBean
    private IncidentsClient incidentsClient;

    @MockitoBean
    private AvisClient avisClient;

    // =========================================================================
    // ASYNC 1 : Saga BookingConfirmed & BookingCancelled (Idempotent + Failed)
    // =========================================================================

    @Test
    void async1_bookingConfirmedLocksEscrowIdempotentlyAndBookingCancelledAppliesPolicy() throws Exception {
        String passengerId = "async-pass-" + UUID.randomUUID();
        String driverId = "async-drv-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 20_000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 30_000L;
        String confirmEventId = "evt-confirm-" + UUID.randomUUID();

        createWallet(passengerId, "80.00");

        BookingConfirmedEvent confirmEvent = new BookingConfirmedEvent(
                confirmEventId, bookingId, rideId, passengerId, driverId, new BigDecimal("40.00"), "Tunis -> Sousse");

        // Consommation du message RabbitMQ
        consumer.onBookingConfirmed(confirmEvent);
        // Redelivery dupliquee : ne doit PAS debiter deux fois!
        consumer.onBookingConfirmed(confirmEvent);

        assertThat(getWallet(passengerId).path("balance").decimalValue()).isEqualByComparingTo("40.00");
        Payment payment = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.HELD);
        assertThat(processedEventRepository.existsById(confirmEventId)).isTrue();

        verify(rabbitTemplate, times(1)).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYMENT_SUCCEEDED),
                any(PaymentOutcomeEvent.class)
        );

        // Annulation 10h avant depart -> 50% rembourse passager (20.00), 18.00 conducteur (20 - 10% fee = 2.00)
        String cancelEventId = "evt-cancel-" + UUID.randomUUID();
        BookingCancelledEvent cancelEvent = new BookingCancelledEvent(
                cancelEventId, bookingId, false, 10.0, "Imprevu");
        consumer.onBookingCancelled(cancelEvent);
        consumer.onBookingCancelled(cancelEvent); // idempotent

        assertThat(getWallet(passengerId).path("balance").decimalValue()).isEqualByComparingTo("60.00");
        assertThat(getWallet(driverId).path("balance").decimalValue()).isEqualByComparingTo("18.00");
        Payment updated = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    @Test
    void async1_bookingConfirmedWithInsufficientFundsRecordsFailedAndPublishesPaymentFailed() throws Exception {
        String passengerId = "async-poor-" + UUID.randomUUID();
        String driverId = "async-drv-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 25_000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 35_000L;

        createWallet(passengerId, "5.00");
        consumer.onBookingConfirmed(new BookingConfirmedEvent(
                "evt-fail-" + UUID.randomUUID(), bookingId, rideId, passengerId, driverId, new BigDecimal("25.00"), "Too pricey"));

        assertThat(getWallet(passengerId).path("balance").decimalValue()).isEqualByComparingTo("5.00");
        Payment failed = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(PaymentStatus.FAILED);

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYMENT_FAILED),
                any(PaymentOutcomeEvent.class)
        );
    }

    // =========================================================================
    // ASYNC 2 : RideCompleted -> Dispute Freeze & Driver Auto-Settlement
    // =========================================================================

    @Test
    void async2_rideCompletedFreezesOnIncidentAndSettlesWithTrustedDriverCommission() throws Exception {
        String passengerId = "async-p2-" + UUID.randomUUID();
        String driverId = "async-d2-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 40_000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 50_000L;

        createWallet(passengerId, "100.00");
        consumer.onBookingConfirmed(new BookingConfirmedEvent(
                "evt-c2-" + UUID.randomUUID(), bookingId, rideId, passengerId, driverId, new BigDecimal("60.00"), "Tunis -> Sfax"));

        // 1. Si un incident grave est actif, les fonds restent HELD
        consumer.onRideCompleted(new RideCompletedEvent(
                "evt-rc-freeze-" + UUID.randomUUID(), rideId, driverId, "Tunis", "Sfax", 90.0, 4, true));
        assertThat(paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow().getStatus())
                .isEqualTo(PaymentStatus.HELD);

        // 2. Sans incident grave + conducteur TRUSTED (score 90, 4 avis -> commission 5% = 3.00 TND, net = 57.00 TND)
        consumer.onRideCompleted(new RideCompletedEvent(
                "evt-rc-ok-" + UUID.randomUUID(), rideId, driverId, "Tunis", "Sfax", 90.0, 4, false));

        Payment settled = paymentRepository.findTopByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow();
        assertThat(settled.getStatus()).isEqualTo(PaymentStatus.RELEASED);
        assertThat(settled.getPlatformFee()).isEqualByComparingTo("3.00");
        assertThat(settled.getNetDriverAmount()).isEqualByComparingTo("57.00");
        assertThat(getWallet(driverId).path("balance").decimalValue()).isEqualByComparingTo("57.00");

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYOUT_RELEASED),
                any(PayoutReleasedEvent.class)
        );
    }

    // =========================================================================
    // ASYNC 3 : RewardRedeemed -> Auto-provisionnement + Idempotence + Plafond 30j
    // =========================================================================

    @Test
    void async3_rewardRedeemedAutoCreatesWalletIsIdempotentAndEnforcesMonthlyCap() throws Exception {
        String userId = "async-loyal-" + UUID.randomUUID();
        String eventId = "evt-rew-" + UUID.randomUUID();

        // L'utilisateur n'a pas encore de portefeuille -> creation automatique + credit 45.00 TND
        RewardRedeemedEvent event = new RewardRedeemedEvent(
                eventId, userId, UUID.randomUUID(), "Bon 45 TND", 300, new BigDecimal("45.00"));
        consumer.onRewardRedeemed(event);
        consumer.onRewardRedeemed(event); // redelivery idempotente!

        assertThat(getWallet(userId).path("balance").decimalValue()).isEqualByComparingTo("45.00");

        // Deuxieme credit qui depasserait le plafond mensuel de 500 TND (45 + 480 > 500) -> rejete
        String capEventId = "evt-rew-cap-" + UUID.randomUUID();
        consumer.onRewardRedeemed(new RewardRedeemedEvent(
                capEventId, userId, UUID.randomUUID(), "Bon geant", 2000, new BigDecimal("480.00")));

        assertThat(getWallet(userId).path("balance").decimalValue()).isEqualByComparingTo("45.00");
        assertThat(processedEventRepository.findById(capEventId).orElseThrow().getEventType())
                .isEqualTo("REWARD_REDEEMED_CAP_EXCEEDED");
    }

    // =========================================================================
    // REST Async Event Trigger Controller (/payments/events/*)
    // =========================================================================

    @Test
    void asyncEventsControllerPublishesToRabbitMQAndListsProcessedEvents() throws Exception {
        JsonNode resp = read(mvc.perform(post("/payments/events/reward-redeemed")
                        .contentType("application/json")
                        .content("""
                                {"userId":"u-99","rewardName":"Voucher 10 TND","pointsSpent":100,"creditAmountDT":10.00}
                                """))
                .andExpect(status().isAccepted())
                .andReturn());

        assertThat(resp.path("exchange").asText()).isEqualTo(RabbitMQConfig.ROADMATES_EXCHANGE);
        assertThat(resp.path("routingKey").asText()).isEqualTo(RabbitMQConfig.RK_REWARD_REDEEMED);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_REWARD_REDEEMED),
                any(RewardRedeemedEvent.class)
        );

        mvc.perform(get("/payments/events/processed"))
                .andExpect(status().isOk());
    }

    private void createWallet(String ownerId, String balance) throws Exception {
        mvc.perform(post("/wallets")
                        .contentType("application/json")
                        .content("""
                                {"ownerId":"%s","initialBalance":%s}
                                """.formatted(ownerId, balance)))
                .andExpect(status().isCreated());
    }

    private JsonNode getWallet(String ownerId) throws Exception {
        return read(mvc.perform(get("/wallets/me").header("X-User-Id", ownerId))
                .andExpect(status().isOk()).andReturn());
    }

    private JsonNode read(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
