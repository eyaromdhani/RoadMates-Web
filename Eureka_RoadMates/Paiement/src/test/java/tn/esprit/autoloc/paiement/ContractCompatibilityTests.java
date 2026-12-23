package tn.esprit.autoloc.paiement;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tn.esprit.autoloc.paiement.client.FideliteClient;
import tn.esprit.autoloc.paiement.client.dto.*;
import tn.esprit.autoloc.paiement.dto.*;
import tn.esprit.autoloc.paiement.entity.*;
import tn.esprit.autoloc.paiement.messaging.consumer.PaymentEventConsumer;
import tn.esprit.autoloc.paiement.messaging.event.*;
import tn.esprit.autoloc.paiement.repository.*;
import tn.esprit.autoloc.paiement.service.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Messages et appels reels de Reservation et Fidelite : jamais de double debit, remboursement ou credit. */
@SpringBootTest
class ContractCompatibilityTests {

    @Autowired ObjectMapper json;
    @Autowired PaymentEventConsumer consumer;
    @Autowired PaymentService paymentService;
    @Autowired WalletService walletService;
    @Autowired PaymentSyncOrchestrationService orchestration;
    @Autowired WalletRepository wallets;
    @Autowired PaymentRepository payments;
    @MockitoBean RabbitTemplate rabbitTemplate;
    @MockitoBean FideliteClient fidelite;

    private final long passenger = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000L);
    private final long booking = passenger + 1;
    private final long ride = passenger + 2;
    private final String driver = UUID.randomUUID().toString();

    private Payment paidBooking() throws Exception {
        walletService.ensureExists("" + passenger);
        walletService.deposit("" + passenger, new AmountRequest(new BigDecimal("50.00"), "test"));
        Payment p = paymentService.pay("" + passenger, new CreatePaymentRequest(driver, new BigDecimal("20.00"), "S3"));
        consumer.onBookingConfirmed(json.readValue(bookingJson("booking.confirmed", p.getId(), 5), BookingConfirmedEvent.class));
        return p;
    }

    private String bookingJson(String type, UUID paymentId, double hours) {
        return """
                {"eventId":"%s","type":"%s","reservationId":%d,"bookingId":%d,"rideId":%d,"driverId":"%s",
                 "passengerId":%d,"seats":1,"status":"X","reason":"r","paymentId":"%s","amount":20.00,
                 "cancelledByDriver":false,"hoursBeforeDeparture":%s}
                """.formatted(UUID.randomUUID(), type, booking, booking, ride, driver, passenger, paymentId, hours);
    }

    private void assertBalance(String owner, String expected) {
        assertThat(wallets.findByOwnerId(owner).orElseThrow().getBalance()).isEqualByComparingTo(expected);
    }

    @Test
    void confirmationHoldsTheExistingPaymentThenRideCompletionPaysTheDriver() throws Exception {
        Payment p = paidBooking();
        assertBalance("" + passenger, "30.00");
        assertThat(payments.findById(p.getId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.HELD);

        consumer.onRideCompleted(json.readValue("""
                {"eventId":"%s","rideId":%d,"driverId":"%s","fromCity":"Tunis","toCity":"Sfax","seatsBooked":1,
                 "occupancyRate":0.5,"revenue":20,"passengerIds":["%d"]}
                """.formatted(UUID.randomUUID(), ride, driver, passenger), RideCompletedEvent.class));
        assertThat(payments.findById(p.getId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.RELEASED);
        assertBalance(driver, "18.00");
        assertBalance("" + passenger, "30.00");
    }

    @Test
    void refundAlreadyDoneByReservationIsNotRepeated() throws Exception {
        Payment p = paidBooking();
        paymentService.refund("" + passenger, p.getId());
        consumer.onBookingCancelled(json.readValue(bookingJson("booking.cancelled", p.getId(), 48), BookingCancelledEvent.class));
        assertBalance("" + passenger, "50.00");
    }

    @Test
    void cancellationUnderTwoHoursCompensatesTheDriver() throws Exception {
        Payment p = paidBooking();
        consumer.onBookingCancelled(json.readValue(bookingJson("booking.cancelled", p.getId(), 1), BookingCancelledEvent.class));
        assertBalance("" + passenger, "30.00");
        assertBalance(driver, "18.00");
    }

    @Test
    void cancellationBetween2And24HoursSharesTheMoneyEvenIfItArrivesBeforeTheConfirmation() throws Exception {
        String user = "" + passenger;
        walletService.ensureExists(user);
        walletService.deposit(user, new AmountRequest(new BigDecimal("50.00"), "test"));
        Payment p = paymentService.pay(user, new CreatePaymentRequest(driver, new BigDecimal("20.00"), "S3"));
        consumer.onBookingCancelled(json.readValue(bookingJson("booking.cancelled", p.getId(), 10), BookingCancelledEvent.class));
        consumer.onBookingConfirmed(json.readValue(bookingJson("booking.confirmed", p.getId(), 10), BookingConfirmedEvent.class));
        assertBalance(user, "40.00");
        assertBalance(driver, "9.00");
        assertThat(payments.findById(p.getId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
    }

    @Test
    void rewardAlreadyDepositedByFideliteIsCreditedOnce() {
        String user = "" + passenger;
        UUID rewardId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        RewardDto reward = new RewardDto(rewardId, "Bon 10", 100, new BigDecimal("10.00"), true);
        when(fidelite.getReward(rewardId)).thenReturn(reward);
        when(fidelite.getAccountByUser(user)).thenReturn(new LoyaltyAccountDto(UUID.randomUUID(), user, 200, "BRONZE"));
        when(fidelite.redeemReward(user, rewardId)).thenAnswer(i -> {
            // Fidelite rappelle Paiement depuis une autre transaction pendant l'echange
            java.util.concurrent.CompletableFuture.runAsync(() -> walletService.deposit(user,
                    new AmountRequest(new BigDecimal("10.00"), "Fidelite reward Bon 10 [" + eventId + "]")))
                    .get(3, java.util.concurrent.TimeUnit.SECONDS);
            return new PointTransactionDto(UUID.randomUUID(), -100, "REDEMPTION", null, eventId, reward,
                    new BigDecimal("10.00"), Instant.now());
        });
        assertThat(orchestration.redeemRewardToWallet(user, rewardId).newWalletBalance()).isEqualByComparingTo("10.00");
        assertBalance(user, "10.00");
    }

    @Test
    void rewardEventPublishedByFideliteIsUnderstood() throws Exception {
        consumer.onRewardRedeemed(json.readValue("""
                {"eventId":"%s","userId":"%d","points":100,"amountDT":10.00,"rewardId":"%s"}
                """.formatted(UUID.randomUUID(), passenger, UUID.randomUUID()), RewardRedeemedEvent.class));
        assertBalance("" + passenger, "10.00");
    }
}
