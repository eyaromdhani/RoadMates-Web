package tn.esprit.autoloc.paiement.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.autoloc.paiement.client.AvisClient;
import tn.esprit.autoloc.paiement.client.IncidentsClient;
import tn.esprit.autoloc.paiement.client.dto.IncidentDto;
import tn.esprit.autoloc.paiement.client.dto.TrustScoreDto;
import tn.esprit.autoloc.paiement.entity.*;
import tn.esprit.autoloc.paiement.messaging.event.*;
import tn.esprit.autoloc.paiement.messaging.producer.PaymentEventProducer;
import tn.esprit.autoloc.paiement.repository.PaymentRepository;
import tn.esprit.autoloc.paiement.repository.ProcessedEventRepository;
import tn.esprit.autoloc.paiement.repository.WalletRepository;
import tn.esprit.autoloc.paiement.repository.WalletTransactionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Traitement metier transactionnel des 3 fonctionnalites asynchrones RabbitMQ de MS3 Paiement :
 *  1) Saga Reservation : BookingConfirmed -> blocage escrow HELD + publication PaymentSucceeded/PaymentFailed,
 *                        BookingCancelled -> remboursement progressif + compensation conducteur
 *  2) Fin de trajet    : RideCompleted -> controle incidents graves + commission dynamique + versement conducteur PAYOUT
 *  3) Fidelite         : RewardRedeemed -> credit portefeuille REWARD_CREDIT idempotent avec plafond mensuel anti-abus
 */
@Service
public class PaymentAsyncEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(PaymentAsyncEventProcessor.class);
    private static final List<PaymentStatus> ACTIVE_STATUSES =
            List.of(PaymentStatus.HELD, PaymentStatus.RELEASED, PaymentStatus.COMPLETED);

    private final WalletRepository wallets;
    private final PaymentRepository payments;
    private final WalletTransactionRepository transactions;
    private final ProcessedEventRepository processedEvents;
    private final WalletService walletService;
    private final CancellationPolicyCalculator cancellationPolicy;
    private final CommissionCalculator commissionCalculator;
    private final PaymentEventProducer eventProducer;
    private final IncidentsClient incidentsClient;
    private final AvisClient avisClient;
    private final BigDecimal monthlyRewardCreditLimit;

    public PaymentAsyncEventProcessor(
            WalletRepository wallets,
            PaymentRepository payments,
            WalletTransactionRepository transactions,
            ProcessedEventRepository processedEvents,
            WalletService walletService,
            CancellationPolicyCalculator cancellationPolicy,
            CommissionCalculator commissionCalculator,
            PaymentEventProducer eventProducer,
            IncidentsClient incidentsClient,
            AvisClient avisClient,
            @Value("${paiement.reward-credit.monthly-limit:500}") BigDecimal monthlyRewardCreditLimit) {
        this.wallets = wallets;
        this.payments = payments;
        this.transactions = transactions;
        this.processedEvents = processedEvents;
        this.walletService = walletService;
        this.cancellationPolicy = cancellationPolicy;
        this.commissionCalculator = commissionCalculator;
        this.eventProducer = eventProducer;
        this.incidentsClient = incidentsClient;
        this.avisClient = avisClient;
        this.monthlyRewardCreditLimit = monthlyRewardCreditLimit;
    }

    // =========================================================================
    // ASYNC FEATURE 1A : Saga BookingConfirmed -> Escrow HELD ou FAILED + Event
    // =========================================================================

    @Transactional
    public void processBookingConfirmed(BookingConfirmedEvent event) {
        String eventId = normalizeEventId(event.eventId(), "booking-confirmed-" + event.bookingId());
        if (processedEvents.existsById(eventId)) {
            log.info("Evenement BookingConfirmed deja traite (idempotence) : {}", eventId);
            return;
        }
        if (payments.existsByBookingIdAndStatusIn(event.bookingId(), ACTIVE_STATUSES)) {
            processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CONFIRMED_SKIPPED",
                    "Booking #" + event.bookingId() + " already has an active payment"));
            return;
        }

        // Reservation a deja debite le passager : on rattache ce paiement, sans jamais debiter une 2e fois
        if (event.paymentId() != null) {
            linkExistingPayment(event, eventId);
            return;
        }

        if (event.amount() == null) {
            processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CONFIRMED_SKIPPED",
                    "No amount nor paymentId for booking #" + event.bookingId()));
            return;
        }

        BigDecimal amount = event.amount().setScale(2, RoundingMode.HALF_UP);
        String payerId = event.passengerId().trim();
        String driverId = event.driverId().trim();
        Optional<Wallet> walletOpt = wallets.findByOwnerIdForUpdate(payerId);

        if (walletOpt.isEmpty() || walletOpt.get().getBalance().compareTo(amount) < 0) {
            String reason = walletOpt.isEmpty()
                    ? "Portefeuille introuvable pour le passager " + payerId
                    : "Solde insuffisant (" + walletOpt.get().getBalance() + " TND < " + amount + " TND)";

            UUID failedPaymentId = null;
            if (walletOpt.isPresent()) {
                Payment failed = payments.save(Payment.failedEscrow(
                        walletOpt.get(), event.bookingId(), event.rideId(), driverId, amount, reason, "async-" + eventId));
                failedPaymentId = failed.getId();
            }

            processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CONFIRMED_FAILED", reason));
            eventProducer.publishPaymentFailed(new PaymentOutcomeEvent(
                    UUID.randomUUID().toString(),
                    failedPaymentId,
                    event.bookingId(),
                    event.rideId(),
                    payerId,
                    driverId,
                    amount,
                    PaymentStatus.FAILED.name(),
                    reason,
                    Instant.now()
            ));
            return;
        }

        Wallet wallet = walletOpt.get();
        wallet.setBalance(wallet.getBalance().subtract(amount).setScale(2, RoundingMode.HALF_UP));
        String description = (event.description() != null && !event.description().isBlank())
                ? event.description().trim()
                : "Escrow async reservation #" + event.bookingId() + " (trajet #" + event.rideId() + ")";

        Payment payment = payments.save(Payment.escrowHold(
                wallet,
                event.bookingId(),
                event.rideId(),
                driverId,
                amount,
                BigDecimal.ZERO.setScale(2),
                amount,
                description,
                "async-" + eventId
        ));

        transactions.save(new WalletTransaction(
                wallet,
                payment,
                WalletTransactionType.PAYMENT,
                amount,
                description,
                "booking:" + event.bookingId()
        ));

        processedEvents.save(new ProcessedEvent(
                eventId,
                "BOOKING_CONFIRMED",
                "Escrow HELD " + amount + " TND for booking #" + event.bookingId()
        ));

        eventProducer.publishPaymentSucceeded(new PaymentOutcomeEvent(
                UUID.randomUUID().toString(),
                payment.getId(),
                event.bookingId(),
                event.rideId(),
                payerId,
                driverId,
                amount,
                PaymentStatus.HELD.name(),
                "Escrow funds locked via RabbitMQ saga",
                Instant.now()
        ));
    }

    // =========================================================================
    // ASYNC FEATURE 1B : Saga BookingCancelled -> Remboursement progressif auto
    // =========================================================================

    @Transactional
    public void processBookingCancelled(BookingCancelledEvent event) {
        String eventId = normalizeEventId(event.eventId(), "booking-cancelled-" + event.bookingId());
        if (processedEvents.existsById(eventId)) {
            log.info("Evenement BookingCancelled deja traite (idempotence) : {}", eventId);
            return;
        }

        Optional<Payment> heldOpt = payments.findByBookingIdAndStatusForUpdate(event.bookingId(), PaymentStatus.HELD);
        // Paiement pas encore rattache (annulation arrivee avant booking.confirmed, ou ancien paiement)
        if (heldOpt.isEmpty() && event.paymentId() != null && event.passengerId() != null) {
            heldOpt = payments.findByIdAndWalletOwnerIdForUpdate(event.paymentId(), event.passengerId().trim())
                    .filter(p -> p.getStatus() == PaymentStatus.COMPLETED);
            heldOpt.ifPresent(p -> p.holdForBooking(event.bookingId(), event.rideId()));
        }
        if (heldOpt.isEmpty()) {
            processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CANCELLED_NOOP",
                    "No HELD payment found for booking #" + event.bookingId()));
            return;
        }

        Payment payment = heldOpt.get();
        double hoursBefore = event.hoursBeforeDeparture() == null ? 24.0 : event.hoursBeforeDeparture();
        CancellationPolicyCalculator.CancellationOutcome outcome =
                cancellationPolicy.evaluate(payment.getAmount(), event.cancelledByDriver(), hoursBefore);

        String passengerId = payment.getWallet().getOwnerId();
        String driverId = payment.getRecipientId();
        Wallet passengerWallet = wallets.findByOwnerIdForUpdate(passengerId).orElseThrow();

        if (outcome.passengerRefund().signum() > 0) {
            passengerWallet.setBalance(passengerWallet.getBalance()
                    .add(outcome.passengerRefund()).setScale(2, RoundingMode.HALF_UP));
            transactions.save(new WalletTransaction(
                    passengerWallet,
                    null,
                    WalletTransactionType.REFUND,
                    outcome.passengerRefund(),
                    "Remboursement async (" + outcome.refundPercentage() + "%) reservation #"
                            + event.bookingId() + " [" + outcome.policyCode() + "]",
                    "booking:" + event.bookingId()
            ));
        }

        if (outcome.driverCompensation().signum() > 0 && driverId != null && !driverId.isBlank()) {
            Wallet driverWallet = walletService.getOrCreateForUpdate(driverId);
            driverWallet.setBalance(driverWallet.getBalance()
                    .add(outcome.driverCompensation()).setScale(2, RoundingMode.HALF_UP));
            transactions.save(new WalletTransaction(
                    driverWallet,
                    null,
                    WalletTransactionType.PAYOUT,
                    outcome.driverCompensation(),
                    "Compensation async annulation tardive reservation #" + event.bookingId(),
                    "booking:" + event.bookingId()
            ));
        }

        if (outcome.refundPercentage() == 100) {
            payment.markRefunded();
        } else {
            payment.markPartiallyRefunded(
                    outcome.passengerRefund(), outcome.platformFee(), outcome.driverCompensation());
        }

        String summary = "Cancelled booking #" + event.bookingId() + " [" + outcome.policyCode()
                + "]: passengerRefund=" + outcome.passengerRefund()
                + " TND, driverComp=" + outcome.driverCompensation() + " TND";
        processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CANCELLED", summary));
        eventProducer.envoyerNotification("Remboursement asynchrone traite : " + summary);
    }

    // =========================================================================
    // ASYNC FEATURE 2 : RideCompleted -> Verification incidents + Versement conducteur
    // =========================================================================

    @Transactional
    public void processRideCompleted(RideCompletedEvent event) {
        String eventId = normalizeEventId(event.eventId(), "ride-completed-" + event.rideId());
        if (processedEvents.existsById(eventId)) {
            log.info("Evenement RideCompleted deja traite (idempotence) : {}", eventId);
            return;
        }

        List<Payment> heldPayments = payments.findByRideIdAndStatusForUpdate(event.rideId(), PaymentStatus.HELD);
        if (heldPayments.isEmpty()) {
            processedEvents.save(new ProcessedEvent(eventId, "RIDE_COMPLETED_NOOP",
                    "No HELD payments found for ride #" + event.rideId()));
            return;
        }

        // Controle litige / incident grave (payload ou appel resilient vers MS6 Incidents)
        if (hasBlockingSevereIncident(event)) {
            String msg = "Versement asynchrone GELE pour le trajet #" + event.rideId()
                    + " : incident grave HIGH/CRITICAL actif. Les fonds restent bloques en escrow.";
            processedEvents.save(new ProcessedEvent(eventId, "RIDE_COMPLETED_FROZEN_DISPUTE", msg));
            eventProducer.envoyerNotification(msg);
            return;
        }

        String driverId = event.driverId().trim();
        CommissionCalculator.CommissionTier tier = resolveCommissionForAsyncRide(event, driverId);
        Wallet driverWallet = walletService.getOrCreateForUpdate(driverId);

        BigDecimal totalGross = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalFees = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalNet = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        String route = (event.fromCity() != null && event.toCity() != null)
                ? event.fromCity() + " -> " + event.toCity()
                : "trajet #" + event.rideId();

        for (Payment p : heldPayments) {
            BigDecimal fee = commissionCalculator.computeFee(p.getAmount(), tier.rate());
            BigDecimal net = p.getAmount().subtract(fee).setScale(2, RoundingMode.HALF_UP);
            p.markReleased(fee, net);

            totalGross = totalGross.add(p.getAmount()).setScale(2, RoundingMode.HALF_UP);
            totalFees = totalFees.add(fee).setScale(2, RoundingMode.HALF_UP);
            totalNet = totalNet.add(net).setScale(2, RoundingMode.HALF_UP);

            transactions.save(new WalletTransaction(
                    driverWallet,
                    null,
                    WalletTransactionType.PAYOUT,
                    net,
                    "Versement async " + route + " (reservation #" + p.getBookingId()
                            + ", palier " + tier.tierName() + ")",
                    "ride:" + event.rideId() + ":booking:" + p.getBookingId()
            ));
        }

        driverWallet.setBalance(driverWallet.getBalance().add(totalNet).setScale(2, RoundingMode.HALF_UP));

        processedEvents.save(new ProcessedEvent(
                eventId,
                "RIDE_COMPLETED_SETTLED",
                "Released " + heldPayments.size() + " payment(s) for ride #" + event.rideId()
                        + ": net=" + totalNet + " TND (" + tier.tierName() + ")"
        ));

        eventProducer.publishPayoutReleased(new PayoutReleasedEvent(
                UUID.randomUUID().toString(),
                event.rideId(),
                driverId,
                heldPayments.size(),
                totalGross,
                totalFees,
                totalNet,
                tier.rate(),
                Instant.now()
        ));
    }

    // =========================================================================
    // ASYNC FEATURE 3 : RewardRedeemed (MS4 Fidelite -> MS3 Paiement)
    // Credit portefeuille idempotent + auto-provisionnement + plafond anti-abus 30j
    // =========================================================================

    @Transactional
    public void processRewardRedeemed(RewardRedeemedEvent event) {
        String eventId = normalizeEventId(event.eventId(), "reward-redeemed-" + UUID.randomUUID());
        // "reward-redeem:" = deja credite par POST /wallets/me/redeem-reward
        if (processedEvents.existsById(eventId) || processedEvents.existsById("reward-redeem:" + eventId)) {
            log.info("Evenement RewardRedeemed deja traite (idempotence) : {}", eventId);
            return;
        }

        String userId = event.userId().trim();
        BigDecimal credit = event.creditAmountDT().setScale(2, RoundingMode.HALF_UP);
        if (credit.signum() <= 0) {
            processedEvents.save(new ProcessedEvent(eventId, "REWARD_REDEEMED_INVALID",
                    "Invalid credit amount: " + credit));
            return;
        }

        // Controle anti-abus : plafond mensuel de credit issu des recompenses fidelite
        Instant thirtyDaysAgo = Instant.now().minus(30, ChronoUnit.DAYS);
        BigDecimal recentCredits = transactions.sumAmountByOwnerIdAndTypeSince(
                userId, WalletTransactionType.REWARD_CREDIT, thirtyDaysAgo);
        if (recentCredits.add(credit).compareTo(monthlyRewardCreditLimit) > 0) {
            String msg = "Credit fidelite rejete pour " + userId + " (+" + credit
                    + " TND) : plafond mensuel de " + monthlyRewardCreditLimit + " TND depasse.";
            processedEvents.save(new ProcessedEvent(eventId, "REWARD_REDEEMED_CAP_EXCEEDED", msg));
            eventProducer.envoyerNotification(msg);
            return;
        }

        Wallet wallet = walletService.getOrCreateForUpdate(userId);
        wallet.setBalance(wallet.getBalance().add(credit).setScale(2, RoundingMode.HALF_UP));

        String rewardLabel = (event.rewardName() != null && !event.rewardName().isBlank())
                ? event.rewardName().trim()
                : String.valueOf(event.rewardId());

        transactions.save(new WalletTransaction(
                wallet,
                null,
                WalletTransactionType.REWARD_CREDIT,
                credit,
                "Credit fidelite async (" + rewardLabel + ", " + event.pointsSpent() + " pts)",
                "reward-event:" + eventId
        ));

        processedEvents.save(new ProcessedEvent(
                eventId,
                "REWARD_REDEEMED",
                "Credited " + credit + " TND to " + userId + " (reward=" + rewardLabel + ")"
        ));

        eventProducer.envoyerNotification("Portefeuille credite par fidelite : +" + credit
                + " TND pour " + userId + " (nouveau solde : " + wallet.getBalance() + " TND)");
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private void linkExistingPayment(BookingConfirmedEvent event, String eventId) {
        Payment payment = payments.findByIdAndWalletOwnerIdForUpdate(event.paymentId(), event.passengerId().trim())
                .filter(p -> p.getStatus() == PaymentStatus.COMPLETED)
                .orElse(null);
        if (payment == null) {
            processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CONFIRMED_SKIPPED",
                    "Payment " + event.paymentId() + " introuvable ou deja traite (booking #" + event.bookingId() + ")"));
            return;
        }
        payment.holdForBooking(event.bookingId(), event.rideId());
        processedEvents.save(new ProcessedEvent(eventId, "BOOKING_CONFIRMED_LINKED",
                "Payment " + payment.getId() + " HELD for booking #" + event.bookingId()));
        eventProducer.publishPaymentSucceeded(new PaymentOutcomeEvent(
                UUID.randomUUID().toString(), payment.getId(), event.bookingId(), event.rideId(),
                event.passengerId().trim(), payment.getRecipientId(), payment.getAmount(),
                PaymentStatus.HELD.name(), "Existing payment held until ride completion", Instant.now()));
    }

    private boolean hasBlockingSevereIncident(RideCompletedEvent event) {
        if (Boolean.TRUE.equals(event.hasActiveHighIncident())) {
            return true;
        }
        if (Boolean.FALSE.equals(event.hasActiveHighIncident())) {
            return false;
        }
        try {
            List<IncidentDto> open = incidentsClient.findByStatus("OPEN");
            List<IncidentDto> underReview = incidentsClient.findByStatus("UNDER_REVIEW");
            return containsSevereForRide(open, event.rideId()) || containsSevereForRide(underReview, event.rideId());
        } catch (RuntimeException ex) {
            log.warn("MS6 Incidents indisponible lors du reglement async du trajet #{} : {}",
                    event.rideId(), ex.getMessage());
            return false;
        }
    }

    private boolean containsSevereForRide(List<IncidentDto> incidents, Long rideId) {
        if (incidents == null) {
            return false;
        }
        return incidents.stream().anyMatch(i ->
                rideId.equals(i.tripId())
                        && ("HIGH".equalsIgnoreCase(i.severity()) || "CRITICAL".equalsIgnoreCase(i.severity())));
    }

    private CommissionCalculator.CommissionTier resolveCommissionForAsyncRide(RideCompletedEvent event, String driverId) {
        if (event.driverTrustScore() != null) {
            int reviews = event.driverReviewCount() != null ? event.driverReviewCount() : 5;
            return commissionCalculator.resolveDriverCommission(event.driverTrustScore(), reviews);
        }
        try {
            TrustScoreDto ts = avisClient.getTrustScore(driverId);
            if (ts != null) {
                return commissionCalculator.resolveDriverCommission(ts.score(), ts.reviewCount());
            }
        } catch (FeignException ex) {
            log.info("Score de confiance indisponible pour {} (HTTP {}) : commission STANDARD appliquee",
                    driverId, ex.status());
        } catch (RuntimeException ex) {
            log.warn("Erreur lors de la consultation Avis pour {} : {}", driverId, ex.getMessage());
        }
        return commissionCalculator.resolveDriverCommission(null, null);
    }

    private String normalizeEventId(String eventId, String fallback) {
        return (eventId != null && !eventId.isBlank()) ? eventId.trim() : fallback;
    }
}
