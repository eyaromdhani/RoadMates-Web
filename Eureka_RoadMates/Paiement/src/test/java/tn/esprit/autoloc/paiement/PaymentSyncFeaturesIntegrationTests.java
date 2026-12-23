package tn.esprit.autoloc.paiement;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tn.esprit.autoloc.paiement.client.*;
import tn.esprit.autoloc.paiement.client.dto.*;
import tn.esprit.autoloc.paiement.config.RabbitMQConfig;
import tn.esprit.autoloc.paiement.messaging.event.PaymentOutcomeEvent;
import tn.esprit.autoloc.paiement.messaging.event.PayoutReleasedEvent;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentSyncFeaturesIntegrationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ReservationClient reservationClient;

    @MockitoBean
    private TrajetsClient trajetsClient;

    @MockitoBean
    private FideliteClient fideliteClient;

    @MockitoBean
    private AvisClient avisClient;

    @MockitoBean
    private IncidentsClient incidentsClient;

    @MockitoBean
    private NotificationClient notificationClient;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    // =========================================================================
    // SYNC 1 (1 MS : Fidelite) -> Conversion recompense en credit portefeuille
    // =========================================================================

    @Test
    void sync1_redeemsLoyaltyRewardIntoWalletCreditAndEnforcesPointsAndMonthlyCap() throws Exception {
        String userId = "user-loyalty-" + UUID.randomUUID();
        createWallet(userId, "10.00");
        UUID rewardId = UUID.randomUUID();
        UUID loyaltyEventId = UUID.randomUUID();

        RewardDto reward = new RewardDto(rewardId, "Bon 25 TND", 200, new BigDecimal("25.00"), true);
        LoyaltyAccountDto account = new LoyaltyAccountDto(UUID.randomUUID(), userId, 350, "GOLD");
        PointTransactionDto tx = new PointTransactionDto(
                UUID.randomUUID(), -200, "REDEMPTION", null, loyaltyEventId, reward, new BigDecimal("25.00"), Instant.now());

        when(fideliteClient.getReward(rewardId)).thenReturn(reward);
        when(fideliteClient.getAccountByUser(userId)).thenReturn(account);
        when(fideliteClient.redeemReward(userId, rewardId)).thenReturn(tx);

        JsonNode res = read(mvc.perform(post("/wallets/me/redeem-reward/{rewardId}", rewardId)
                        .header("X-User-Id", userId))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(res.path("creditedAmount").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(res.path("newWalletBalance").decimalValue()).isEqualByComparingTo("35.00");
        assertThat(res.path("loyaltyLevel").asText()).isEqualTo("GOLD");
        assertThat(getWallet(userId).path("balance").decimalValue()).isEqualByComparingTo("35.00");

        // Insuffisance de points -> 409 sans appeler redeemReward une deuxieme fois
        UUID priceyRewardId = UUID.randomUUID();
        when(fideliteClient.getReward(priceyRewardId)).thenReturn(
                new RewardDto(priceyRewardId, "Mega Bon", 5000, new BigDecimal("100.00"), true));
        mvc.perform(post("/wallets/me/redeem-reward/{rewardId}", priceyRewardId)
                        .header("X-User-Id", userId))
                .andExpect(status().isConflict());
        verify(fideliteClient, never()).redeemReward(userId, priceyRewardId);

        // Plafond mensuel 500 TND depasse -> 422 sans appeler redeemReward
        UUID hugeRewardId = UUID.randomUUID();
        when(fideliteClient.getReward(hugeRewardId)).thenReturn(
                new RewardDto(hugeRewardId, "Bon 490 TND", 100, new BigDecimal("490.00"), true));
        mvc.perform(post("/wallets/me/redeem-reward/{rewardId}", hugeRewardId)
                        .header("X-User-Id", userId))
                .andExpect(status().isUnprocessableEntity());
        verify(fideliteClient, never()).redeemReward(userId, hugeRewardId);
    }

    // =========================================================================
    // SYNC 3 (3 MS : Reservation + Trajets + Fidelite) + SYNC 2 (1 MS : Reservation)
    // =========================================================================

    @Test
    void sync3_and_sync2_escrowWithStopPriceAndGoldDiscountThenLateCancellationRefundPolicy() throws Exception {
        long passengerNum = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 1000L;
        String passengerId = String.valueOf(passengerNum);
        String driverId = "driver-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 5000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 9000L;

        createWallet(passengerId, "100.00");

        // Depart dans 8 heures (tranche 2h-24h -> remboursement 50% en cas d'annulation passager)
        LocalDateTime departAt = LocalDateTime.now().plusHours(8);
        IndexTrajetDto indexRide = new IndexTrajetDto(rideId, 99L, "Tunis", "Sfax", departAt, 30.0, 3);
        ReservationDto pendingBooking = new ReservationDto(bookingId, indexRide, passengerNum, 2, "EN_ATTENTE", LocalDateTime.now());
        ReservationDto confirmedBooking = new ReservationDto(bookingId, indexRide, passengerNum, 2, "CONFIRMEE", LocalDateTime.now());
        ReservationDto cancelledBooking = new ReservationDto(bookingId, indexRide, passengerNum, 2, "ANNULEE", LocalDateTime.now());

        RideDto ride = new RideDto(
                rideId, driverId, "Tunis", "Sfax", departAt, 4, new BigDecimal("30.00"), "OPEN",
                List.of(new RideStopDto(1L, "Sousse", 1, new BigDecimal("20.00")))
        );

        when(reservationClient.getBooking(bookingId)).thenReturn(pendingBooking);
        when(reservationClient.confirmPaid(eq(bookingId), any(UUID.class), any(BigDecimal.class))).thenReturn(confirmedBooking);
        when(trajetsClient.getRide(rideId)).thenReturn(ride);
        when(fideliteClient.getAccountByUser(passengerId)).thenReturn(
                new LoyaltyAccountDto(UUID.randomUUID(), passengerId, 400, "GOLD"));

        // SYNC 3 : 2 places jusqu'a Sousse (20 TND/place = 40 TND brut) - 10% GOLD = 36.00 TND
        JsonNode escrow = read(mvc.perform(post("/payments/bookings/{bookingId}/escrow", bookingId)
                        .header("X-User-Id", passengerId)
                        .contentType("application/json")
                        .content("""
                                {"stopCity":"Sousse","idempotencyKey":"idem-%d"}
                                """.formatted(bookingId)))
                .andExpect(status().isCreated())
                .andReturn());

        assertThat(escrow.path("grossAmount").decimalValue()).isEqualByComparingTo("40.00");
        assertThat(escrow.path("loyaltyLevel").asText()).isEqualTo("GOLD");
        assertThat(escrow.path("discountAmount").decimalValue()).isEqualByComparingTo("4.00");
        assertThat(escrow.path("finalAmountCharged").decimalValue()).isEqualByComparingTo("36.00");
        assertThat(escrow.path("paymentStatus").asText()).isEqualTo("HELD");
        assertThat(escrow.path("bookingStatus").asText()).isEqualTo("CONFIRMEE");
        assertThat(escrow.path("remainingWalletBalance").decimalValue()).isEqualByComparingTo("64.00");

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYMENT_SUCCEEDED),
                any(PaymentOutcomeEvent.class)
        );

        // Double paiement sur la meme reservation -> 409 CONFLICT
        mvc.perform(post("/payments/bookings/{bookingId}/escrow", bookingId)
                        .header("X-User-Id", passengerId)
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isConflict());

        // SYNC 2 : Annulation tardive (8h avant depart -> 50% passager = 18.00 TND,
        //           50% retenu = 18.00 TND dont 10% commission = 1.80 TND et 16.20 TND conducteur)
        when(reservationClient.getBooking(bookingId)).thenReturn(confirmedBooking);
        when(reservationClient.cancelRefunded(eq(bookingId), any(BigDecimal.class))).thenReturn(cancelledBooking);

        JsonNode cancelRes = read(mvc.perform(post("/payments/bookings/{bookingId}/cancel-refund", bookingId)
                        .header("X-User-Id", passengerId)
                        .contentType("application/json")
                        .content("""
                                {"cancelledByDriver":false,"reason":"Changement de programme"}
                                """))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(cancelRes.path("paymentStatus").asText()).isEqualTo("PARTIALLY_REFUNDED");
        assertThat(cancelRes.path("refundPercentage").asInt()).isEqualTo(50);
        assertThat(cancelRes.path("refundedToPassenger").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(cancelRes.path("compensatedToDriver").decimalValue()).isEqualByComparingTo("16.20");
        assertThat(cancelRes.path("platformFeeRetained").decimalValue()).isEqualByComparingTo("1.80");
        assertThat(cancelRes.path("policyApplied").asText()).isEqualTo("LATE_CANCELLATION_2H_TO_24H_HALF_REFUND");
        assertThat(cancelRes.path("bookingStatus").asText()).isEqualTo("ANNULEE");
        assertThat(getWallet(passengerId).path("balance").decimalValue()).isEqualByComparingTo("82.00");
        assertThat(getWallet(driverId).path("balance").decimalValue()).isEqualByComparingTo("16.20");
    }

    @Test
    void sync3_insufficientFundsReturns402AuditsFailedPaymentAndPublishesPaymentFailed() throws Exception {
        long passengerNum = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 2000L;
        String passengerId = String.valueOf(passengerNum);
        String driverId = "driver-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 6000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 12000L;

        createWallet(passengerId, "5.00");

        IndexTrajetDto indexRide = new IndexTrajetDto(rideId, 11L, "Tunis", "Bizerte", LocalDateTime.now().plusDays(2), 15.0, 2);
        when(reservationClient.getBooking(bookingId)).thenReturn(
                new ReservationDto(bookingId, indexRide, passengerNum, 1, "EN_ATTENTE", LocalDateTime.now()));
        when(trajetsClient.getRide(rideId)).thenReturn(
                new RideDto(rideId, driverId, "Tunis", "Bizerte", LocalDateTime.now().plusDays(2), 3,
                        new BigDecimal("15.00"), "OPEN", List.of()));
        // Utilisateur sans compte fidelite (404) -> fallback gracieux BRONZE
        when(fideliteClient.getAccountByUser(passengerId)).thenThrow(notFound("/api/loyalty/accounts/user/" + passengerId));

        mvc.perform(post("/payments/bookings/{bookingId}/escrow", bookingId)
                        .header("X-User-Id", passengerId))
                .andExpect(status().isPaymentRequired());

        // Le solde reste inchange mais une trace FAILED est conservee en base (REQUIRES_NEW)
        assertThat(getWallet(passengerId).path("balance").decimalValue()).isEqualByComparingTo("5.00");
        JsonNode history = read(mvc.perform(get("/payments").header("X-User-Id", passengerId))
                .andExpect(status().isOk()).andReturn());
        assertThat(history.size()).isEqualTo(1);
        assertThat(history.get(0).path("status").asText()).isEqualTo("FAILED");
        assertThat(history.get(0).path("failureReason").asText()).contains("Solde insuffisant");

        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYMENT_FAILED),
                any(PaymentOutcomeEvent.class)
        );
    }

    // =========================================================================
    // SYNC 4 (4 MS : Trajets + Incidents + Avis + Notification)
    // Reglement fin de trajet : gel litige incident grave + commission dynamique
    // =========================================================================

    @Test
    void sync4_freezesPayoutOnOpenCriticalIncidentThenSettlesWithPlatinumCommissionAndNotifications() throws Exception {
        long passengerNum = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 3000L;
        String passengerId = String.valueOf(passengerNum);
        String driverId = "driver-plat-" + UUID.randomUUID();
        long rideId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 7000L;
        long bookingId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000L) + 15000L;

        createWallet(passengerId, "200.00");

        LocalDateTime departAt = LocalDateTime.now().plusDays(1);
        IndexTrajetDto indexRide = new IndexTrajetDto(rideId, 55L, "Ariana", "Sousse", departAt, 50.0, 2);
        when(reservationClient.getBooking(bookingId)).thenReturn(
                new ReservationDto(bookingId, indexRide, passengerNum, 2, "EN_ATTENTE", LocalDateTime.now()));
        when(reservationClient.confirmPaid(eq(bookingId), any(UUID.class), any(BigDecimal.class))).thenReturn(
                new ReservationDto(bookingId, indexRide, passengerNum, 2, "CONFIRMEE", LocalDateTime.now()));
        when(trajetsClient.getRide(rideId)).thenReturn(
                new RideDto(rideId, driverId, "Ariana", "Sousse", departAt, 4, new BigDecimal("50.00"), "OPEN", List.of()));
        when(fideliteClient.getAccountByUser(passengerId)).thenReturn(
                new LoyaltyAccountDto(UUID.randomUUID(), passengerId, 20, "BRONZE"));

        // 1. Blocage escrow : 2 places x 50.00 = 100.00 TND HELD
        mvc.perform(post("/payments/bookings/{bookingId}/escrow", bookingId)
                        .header("X-User-Id", passengerId))
                .andExpect(status().isCreated());

        // 2. Trajet encore OPEN -> reglement refuse (409)
        mvc.perform(post("/payments/rides/{rideId}/settle", rideId))
                .andExpect(status().isConflict());

        // 3. Trajet COMPLETED mais incident CRITICAL OPEN sur ce trajet -> GEL DU VERSEMENT (409)
        when(trajetsClient.getRide(rideId)).thenReturn(
                new RideDto(rideId, driverId, "Ariana", "Sousse", departAt, 4, new BigDecimal("50.00"), "COMPLETED", List.of()));
        when(incidentsClient.findByStatus("OPEN")).thenReturn(List.of(
                new IncidentDto("inc-99", "ACCIDENT", "CRITICAL", "OPEN", "Collision", rideId, passengerNum)));
        when(incidentsClient.findByStatus("UNDER_REVIEW")).thenReturn(List.of());

        mvc.perform(post("/payments/rides/{rideId}/settle", rideId))
                .andExpect(status().isConflict());

        // 4. Incident resolu + conducteur PLATINUM (score 96.0, 8 avis -> commission 3% = 3.00 TND, net = 97.00 TND)
        when(incidentsClient.findByStatus("OPEN")).thenReturn(List.of());
        when(incidentsClient.findByStatus("UNDER_REVIEW")).thenReturn(List.of());
        when(avisClient.getTrustScore(driverId)).thenReturn(new TrustScoreDto(driverId, 4.8, 8, 96.0));
        when(notificationClient.createNotification(anyString(), any(CreateNotificationRequest.class)))
                .thenReturn(Map.of("status", "ok"));

        JsonNode settlement = read(mvc.perform(post("/payments/rides/{rideId}/settle", rideId))
                .andExpect(status().isOk())
                .andReturn());

        assertThat(settlement.path("commissionTier").asText()).isEqualTo("PLATINUM_DRIVER");
        assertThat(settlement.path("appliedCommissionRate").decimalValue()).isEqualByComparingTo("0.03");
        assertThat(settlement.path("paymentsSettledCount").asInt()).isEqualTo(1);
        assertThat(settlement.path("totalGrossAmount").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(settlement.path("totalPlatformFee").decimalValue()).isEqualByComparingTo("3.00");
        assertThat(settlement.path("totalNetPayoutToDriver").decimalValue()).isEqualByComparingTo("97.00");
        assertThat(settlement.path("newDriverWalletBalance").decimalValue()).isEqualByComparingTo("97.00");
        assertThat(settlement.path("notificationSent").asBoolean()).isTrue();

        // Verifier les appels vers MS7 Notification (conducteur + passager) et RabbitMQ PayoutReleased
        verify(notificationClient, times(2)).createNotification(anyString(), any(CreateNotificationRequest.class));
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.ROADMATES_EXCHANGE),
                eq(RabbitMQConfig.RK_PAYOUT_RELEASED),
                any(PayoutReleasedEvent.class)
        );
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

    private FeignException.NotFound notFound(String url) {
        Request req = Request.create(Request.HttpMethod.GET, url, Map.of(), null, StandardCharsets.UTF_8, new RequestTemplate());
        return new FeignException.NotFound("Not found", req, null, Map.of());
    }
}
