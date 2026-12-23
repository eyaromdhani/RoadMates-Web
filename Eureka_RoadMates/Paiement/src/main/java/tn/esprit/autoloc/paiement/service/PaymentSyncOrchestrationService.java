package tn.esprit.autoloc.paiement.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.paiement.client.*;
import tn.esprit.autoloc.paiement.client.dto.*;
import tn.esprit.autoloc.paiement.dto.*;
import tn.esprit.autoloc.paiement.entity.*;
import tn.esprit.autoloc.paiement.messaging.event.PaymentOutcomeEvent;
import tn.esprit.autoloc.paiement.messaging.event.PayoutReleasedEvent;
import tn.esprit.autoloc.paiement.messaging.producer.PaymentEventProducer;
import tn.esprit.autoloc.paiement.repository.PaymentRepository;
import tn.esprit.autoloc.paiement.repository.ProcessedEventRepository;
import tn.esprit.autoloc.paiement.repository.WalletRepository;
import tn.esprit.autoloc.paiement.repository.WalletTransactionRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Orchestrateur des 4 fonctionnalites synchrones inter-microservices de MS3 Paiement :
 *  1) [1 MS : Fidelite] Conversion d'une recompense fidelite en credit portefeuille TND
 *  2) [1 MS : Reservation] Annulation de reservation + remboursement progressif selon politique horaire
 *  3) [3 MS : Reservation + Trajets + Fidelite] Paiement escrow verifie avec tarif d'arret et remise fidelite
 *  4) [4 MS : Trajets + Incidents + Avis + Notification] Reglement de fin de trajet avec gel en cas d'incident grave,
 *     commission dynamique selon score de confiance conducteur, et notification directe
 */
@Service
public class PaymentSyncOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(PaymentSyncOrchestrationService.class);
    private static final List<PaymentStatus> ACTIVE_PAYMENT_STATUSES =
            List.of(PaymentStatus.HELD, PaymentStatus.RELEASED, PaymentStatus.COMPLETED);

    private final WalletRepository wallets;
    private final PaymentRepository payments;
    private final WalletTransactionRepository transactions;
    private final ProcessedEventRepository processedEvents;
    private final WalletService walletService;
    private final FailedPaymentAuditService failedPaymentAuditService;
    private final CancellationPolicyCalculator cancellationPolicy;
    private final CommissionCalculator commissionCalculator;
    private final PaymentEventProducer eventProducer;

    private final ReservationClient reservationClient;
    private final TrajetsClient trajetsClient;
    private final FideliteClient fideliteClient;
    private final AvisClient avisClient;
    private final IncidentsClient incidentsClient;
    private final NotificationClient notificationClient;

    private final BigDecimal monthlyRewardCreditLimit;

    public PaymentSyncOrchestrationService(
            WalletRepository wallets,
            PaymentRepository payments,
            WalletTransactionRepository transactions,
            ProcessedEventRepository processedEvents,
            WalletService walletService,
            FailedPaymentAuditService failedPaymentAuditService,
            CancellationPolicyCalculator cancellationPolicy,
            CommissionCalculator commissionCalculator,
            PaymentEventProducer eventProducer,
            ReservationClient reservationClient,
            TrajetsClient trajetsClient,
            FideliteClient fideliteClient,
            AvisClient avisClient,
            IncidentsClient incidentsClient,
            NotificationClient notificationClient,
            @Value("${paiement.reward-credit.monthly-limit:500}") BigDecimal monthlyRewardCreditLimit) {
        this.wallets = wallets;
        this.payments = payments;
        this.transactions = transactions;
        this.processedEvents = processedEvents;
        this.walletService = walletService;
        this.failedPaymentAuditService = failedPaymentAuditService;
        this.cancellationPolicy = cancellationPolicy;
        this.commissionCalculator = commissionCalculator;
        this.eventProducer = eventProducer;
        this.reservationClient = reservationClient;
        this.trajetsClient = trajetsClient;
        this.fideliteClient = fideliteClient;
        this.avisClient = avisClient;
        this.incidentsClient = incidentsClient;
        this.notificationClient = notificationClient;
        this.monthlyRewardCreditLimit = monthlyRewardCreditLimit;
    }

    // =========================================================================
    // SYNC FEATURE 1 (1 MS : Fidelite)
    // Conversion de points fidelite en credit portefeuille TND
    // =========================================================================

    @Transactional
    public RewardRedemptionResponse redeemRewardToWallet(String ownerId, UUID rewardId) {
        String userId = ownerId.trim();

        // 1. Verifier que la recompense existe et est active dans MS4 Fidelite
        RewardDto reward = callService("Fidelite", () -> fideliteClient.getReward(rewardId));
        if (!reward.active()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette recompense fidelite n'est plus active");
        }
        if (reward.creditAmountDT() == null || reward.creditAmountDT().signum() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "La recompense ne possede aucun montant de credit TND valide");
        }

        // 2. Verifier le solde de points du compte fidelite avant de declencher l'echange
        LoyaltyAccountDto account = callService("Fidelite", () -> fideliteClient.getAccountByUser(userId));
        if (account.pointsBalance() < reward.pointsCost()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Points fidelite insuffisants : " + account.pointsBalance()
                            + " disponibles pour " + reward.pointsCost() + " requis");
        }

        // 3. Verifier le plafond mensuel anti-abus avant de debiter les points dans Fidelite
        BigDecimal creditAmount = reward.creditAmountDT().setScale(2, RoundingMode.HALF_UP);
        Instant thirtyDaysAgo = Instant.now().minus(30, ChronoUnit.DAYS);
        BigDecimal recentRewardCredits = transactions.sumAmountByOwnerIdAndTypeSince(
                userId, WalletTransactionType.REWARD_CREDIT, thirtyDaysAgo);
        if (recentRewardCredits.add(creditAmount).compareTo(monthlyRewardCreditLimit) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Plafond mensuel de credit fidelite atteint (" + monthlyRewardCreditLimit + " TND / 30 jours)");
        }

        // 4. Provisionner le portefeuille SANS le verrouiller : Fidelite y depose le credit pendant l'appel suivant
        walletService.ensureExists(userId);

        // 5. Declencher l'echange cote MS4 Fidelite (deduction atomique des points)
        PointTransactionDto redemptionTx = callService("Fidelite",
                () -> fideliteClient.redeemReward(userId, rewardId));

        UUID loyaltyEventId = redemptionTx.eventId() != null ? redemptionTx.eventId() : UUID.randomUUID();
        String idempotencyEventId = "reward-redeem:" + loyaltyEventId;
        Wallet wallet = walletService.getOrCreateForUpdate(userId);
        if (processedEvents.existsById(idempotencyEventId) || processedEvents.existsById(loyaltyEventId.toString())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette conversion de recompense a deja ete creditee (" + loyaltyEventId + ")");
        }

        // 6. Crediter le portefeuille et tracer la transaction REWARD_CREDIT
        BigDecimal actualCredit = redemptionTx.creditAmountDT() != null
                ? redemptionTx.creditAmountDT().setScale(2, RoundingMode.HALF_UP)
                : creditAmount;
        // Fidelite a pu verser elle-meme le credit (POST /wallets/me/deposit, libelle "... [eventId]") : ne pas le doubler
        WalletTransaction tx = transactions
                .findFirstByWalletOwnerIdAndDescriptionContainingOrderByCreatedAtDesc(userId, "[" + loyaltyEventId + "]")
                .orElse(null);
        if (tx == null) {
            wallet.setBalance(wallet.getBalance().add(actualCredit).setScale(2, RoundingMode.HALF_UP));
            tx = transactions.save(new WalletTransaction(
                    wallet,
                    null,
                    WalletTransactionType.REWARD_CREDIT,
                    actualCredit,
                    "Credit fidelite (" + reward.name() + ", " + reward.pointsCost() + " pts, niveau " + account.level() + ")",
                    "reward:" + rewardId
            ));
        }

        processedEvents.save(new ProcessedEvent(
                idempotencyEventId,
                "REWARD_REDEEMED_SYNC",
                "Credited " + actualCredit + " TND to " + userId + " for reward " + reward.name()
        ));

        eventProducer.envoyerNotification("Credit fidelite applique : +" + actualCredit
                + " TND sur le portefeuille de " + userId + " (recompense : " + reward.name() + ")");

        return new RewardRedemptionResponse(
                wallet.getId(),
                userId,
                rewardId,
                reward.name(),
                reward.pointsCost(),
                actualCredit,
                wallet.getBalance(),
                account.level(),
                loyaltyEventId,
                tx.getId()
        );
    }

    // =========================================================================
    // SYNC FEATURE 2 (1 MS : Reservation)
    // Annulation d'une reservation avec politique de remboursement horaire
    // =========================================================================

    @Transactional
    public CancellationRefundResponse cancelAndRefundBooking(
            String ownerId, Long bookingId, CancelBookingRefundRequest request) {
        String callerId = ownerId.trim();
        boolean cancelledByDriver = request != null && request.cancelledByDriver();

        // 1. Recuperer la reservation dans MS2 Reservation
        ReservationDto booking = callService("Reservation", () -> reservationClient.getBooking(bookingId));
        if ("TERMINEE".equalsIgnoreCase(booking.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La reservation #" + bookingId + " est deja terminee et ne peut plus etre annulee");
        }

        // 2. Recuperer le paiement bloque en escrow (HELD) avec verrou pessimiste
        Payment payment = payments.findByBookingIdAndStatusForUpdate(bookingId, PaymentStatus.HELD)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Aucun paiement HELD en attente trouve pour la reservation #" + bookingId));

        String passengerId = payment.getWallet().getOwnerId();
        String driverId = payment.getRecipientId();
        if (!cancelledByDriver && !passengerId.equals(callerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul le passager proprietaire du paiement peut annuler sa reservation");
        }
        if (cancelledByDriver && driverId != null && !driverId.equals(callerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul le conducteur associe au trajet peut declencher une annulation conducteur");
        }

        // 3. Calculer le delai avant depart et appliquer la politique de remboursement progressive
        double hoursBeforeDeparture = computeHoursBeforeDeparture(booking.ride());
        CancellationPolicyCalculator.CancellationOutcome outcome =
                cancellationPolicy.evaluate(payment.getAmount(), cancelledByDriver, hoursBeforeDeparture);

        // 4. Appliquer les mouvements de portefeuilles (passager + compensation conducteur si applicable)
        Wallet passengerWallet = wallets.findByOwnerIdForUpdate(passengerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Passenger wallet not found"));

        if (outcome.passengerRefund().signum() > 0) {
            passengerWallet.setBalance(passengerWallet.getBalance()
                    .add(outcome.passengerRefund()).setScale(2, RoundingMode.HALF_UP));
            transactions.save(new WalletTransaction(
                    passengerWallet,
                    null,
                    WalletTransactionType.REFUND,
                    outcome.passengerRefund(),
                    "Remboursement (" + outcome.refundPercentage() + "%) reservation #" + bookingId
                            + " [" + outcome.policyCode() + "]",
                    "booking:" + bookingId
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
                    "Compensation annulation tardive reservation #" + bookingId + " [" + outcome.policyCode() + "]",
                    "booking:" + bookingId
            ));
        }

        if (outcome.refundPercentage() == 100) {
            payment.markRefunded();
        } else {
            payment.markPartiallyRefunded(
                    outcome.passengerRefund(),
                    outcome.platformFee(),
                    outcome.driverCompensation()
            );
        }

        // 5. Synchroniser le statut ANNULEE dans MS2 Reservation (remet les places disponibles)
        String finalBookingStatus = booking.status();
        if (!"ANNULEE".equalsIgnoreCase(booking.status())) {
            ReservationDto cancelled = callService("Reservation",
                    () -> reservationClient.cancelRefunded(bookingId, outcome.passengerRefund()));
            finalBookingStatus = cancelled.status();
        }

        eventProducer.envoyerNotification("Annulation reservation #" + bookingId + " [" + outcome.policyCode()
                + "] : remboursement passager " + outcome.passengerRefund()
                + " TND, compensation conducteur " + outcome.driverCompensation() + " TND");

        return new CancellationRefundResponse(
                payment.getId(),
                bookingId,
                payment.getRideId(),
                payment.getStatus(),
                payment.getAmount(),
                outcome.refundPercentage(),
                outcome.passengerRefund(),
                outcome.driverCompensation(),
                outcome.platformFee(),
                roundTwoDecimals(hoursBeforeDeparture),
                outcome.policyCode(),
                finalBookingStatus,
                passengerWallet.getBalance()
        );
    }

    // =========================================================================
    // SYNC FEATURE 3 (3 MS : Reservation + Trajets + Fidelite)
    // Paiement escrow de reservation avec verification tarifaire & remise fidelite
    // =========================================================================

    @Transactional
    public EscrowPaymentResponse payBookingWithEscrow(
            String ownerId, Long bookingId, EscrowPaymentRequest request) {
        String payerId = ownerId.trim();
        String idempotencyKey = (request != null && request.idempotencyKey() != null && !request.idempotencyKey().isBlank())
                ? request.idempotencyKey().trim()
                : null;

        // Protection contre le double paiement
        if (idempotencyKey != null && payments.findByIdempotencyKey(idempotencyKey).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Un paiement avec la cle d'idempotence '" + idempotencyKey + "' existe deja");
        }
        if (payments.existsByBookingIdAndStatusIn(bookingId, ACTIVE_PAYMENT_STATUSES)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La reservation #" + bookingId + " possede deja un paiement actif");
        }

        // 1. MS2 Reservation : verifier la reservation, le passager, les places et le trajet
        ReservationDto booking = callService("Reservation", () -> reservationClient.getBooking(bookingId));
        if (booking.passengerId() != null && !String.valueOf(booking.passengerId()).equals(payerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Vous ne pouvez payer que vos propres reservations (passager attendu : " + booking.passengerId() + ")");
        }
        if ("ANNULEE".equalsIgnoreCase(booking.status()) || "TERMINEE".equalsIgnoreCase(booking.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Impossible de payer une reservation au statut " + booking.status());
        }
        if (booking.ride() == null || booking.ride().officialRideId() == null || booking.seats() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Donnees de reservation invalides (trajet ou nombre de places manquant)");
        }

        Long rideId = booking.ride().officialRideId();
        int seats = booking.seats();

        // 2. MS1 Trajets : verifier le statut officiel du trajet et calculer le tarif autoritaire (avec arret optionnel)
        RideDto ride = callService("Trajets", () -> trajetsClient.getRide(rideId));
        if ("CANCELLED".equalsIgnoreCase(ride.status()) || "COMPLETED".equalsIgnoreCase(ride.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Paiement refuse : le trajet #" + rideId + " est deja " + ride.status());
        }

        BigDecimal unitPrice = resolveAuthoritativeUnitPrice(ride, booking.ride(),
                request == null ? null : request.stopCity());
        BigDecimal grossAmount = unitPrice.multiply(BigDecimal.valueOf(seats)).setScale(2, RoundingMode.HALF_UP);
        String driverId = (ride.driverId() != null && !ride.driverId().isBlank())
                ? ride.driverId()
                : String.valueOf(booking.ride().driverId());
        String route = buildRouteLabel(ride.fromCity(), ride.toCity(), request == null ? null : request.stopCity());

        // 3. MS4 Fidelite : recuperer le niveau de fidelite pour appliquer la remise automatique (0% / 5% / 10%)
        String loyaltyLevel = resolveLoyaltyLevelGracefully(payerId);
        BigDecimal discountRate = commissionCalculator.loyaltyDiscountRate(loyaltyLevel);
        BigDecimal discountAmount = commissionCalculator.applyDiscount(grossAmount, discountRate);
        BigDecimal finalAmount = grossAmount.subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);

        // 4. Verrouiller le portefeuille passager et verifier le solde
        Wallet wallet = wallets.findByOwnerIdForUpdate(payerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found for user " + payerId));

        if (wallet.getBalance().compareTo(finalAmount) < 0) {
            String reason = "Solde insuffisant (" + wallet.getBalance() + " TND < " + finalAmount + " TND)";
            Payment failed = failedPaymentAuditService.recordFailedEscrow(
                    payerId, bookingId, rideId, driverId, finalAmount, reason, idempotencyKey);
            eventProducer.publishPaymentFailed(new PaymentOutcomeEvent(
                    UUID.randomUUID().toString(),
                    failed == null ? null : failed.getId(),
                    bookingId,
                    rideId,
                    payerId,
                    driverId,
                    finalAmount,
                    PaymentStatus.FAILED.name(),
                    reason,
                    Instant.now()
            ));
            throw new InsufficientFundsException(reason);
        }

        // 5. Bloquer les fonds en escrow (HELD) et enregistrer la transaction
        wallet.setBalance(wallet.getBalance().subtract(finalAmount).setScale(2, RoundingMode.HALF_UP));
        String description = (request != null && request.description() != null && !request.description().isBlank())
                ? request.description().trim()
                : "Escrow reservation #" + bookingId + " (" + route + ", " + seats + " place(s), niveau " + loyaltyLevel + ")";

        Payment payment = payments.save(Payment.escrowHold(
                wallet,
                bookingId,
                rideId,
                driverId,
                grossAmount,
                discountAmount,
                finalAmount,
                description,
                idempotencyKey
        ));

        transactions.save(new WalletTransaction(
                wallet,
                payment,
                WalletTransactionType.PAYMENT,
                finalAmount,
                description,
                "booking:" + bookingId
        ));

        // 6. Confirmer la reservation dans MS2 Reservation (si echec, rollback automatique de l'escrow!)
        String bookingStatus = booking.status();
        if (!"CONFIRMEE".equalsIgnoreCase(booking.status())) {
            ReservationDto confirmed = callService("Reservation",
                    () -> reservationClient.confirmPaid(bookingId, payment.getId(), finalAmount));
            bookingStatus = confirmed.status();
        }

        // 7. Publier PaymentSucceeded dans RabbitMQ
        eventProducer.publishPaymentSucceeded(new PaymentOutcomeEvent(
                UUID.randomUUID().toString(),
                payment.getId(),
                bookingId,
                rideId,
                payerId,
                driverId,
                finalAmount,
                PaymentStatus.HELD.name(),
                "Escrow locked and booking confirmed",
                Instant.now()
        ));

        return new EscrowPaymentResponse(
                payment.getId(),
                bookingId,
                rideId,
                route,
                payerId,
                driverId,
                seats,
                unitPrice,
                grossAmount,
                loyaltyLevel,
                discountRate,
                discountAmount,
                finalAmount,
                payment.getStatus(),
                bookingStatus,
                wallet.getBalance()
        );
    }

    // =========================================================================
    // SYNC FEATURE 4 (4 MS : Trajets + Incidents + Avis + Notification)
    // Reglement de fin de trajet : controle incidents graves + commission score de confiance
    // + versement conducteur + notification directe
    // =========================================================================

    @Transactional
    public RideSettlementResponse settleCompletedRide(Long rideId) {
        // 1. MS1 Trajets : verifier que le trajet est bien termine (COMPLETED)
        RideDto ride = callService("Trajets", () -> trajetsClient.getRide(rideId));
        if (!"COMPLETED".equalsIgnoreCase(ride.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le trajet #" + rideId + " n'est pas encore termine (statut actuel : " + ride.status()
                            + "). Les fonds escrow restent bloques.");
        }

        // 2. Recuperer tous les paiements HELD pour ce trajet
        List<Payment> heldPayments = payments.findByRideIdAndStatusForUpdate(rideId, PaymentStatus.HELD);
        if (heldPayments.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Aucun paiement HELD a regler pour le trajet #" + rideId);
        }

        // 3. MS6 Incidents : verifier l'absence d'incident grave (HIGH / CRITICAL) non resolu
        List<IncidentDto> unresolvedIncidents = fetchUnresolvedIncidentsForRide(rideId);
        List<IncidentDto> blockingIncidents = unresolvedIncidents.stream()
                .filter(i -> "HIGH".equalsIgnoreCase(i.severity()) || "CRITICAL".equalsIgnoreCase(i.severity()))
                .toList();
        if (!blockingIncidents.isEmpty()) {
            String details = blockingIncidents.stream()
                    .map(i -> i.id() + "(" + i.type() + "/" + i.severity() + ")")
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("");
            eventProducer.envoyerNotification("ALERTE GEL PAIEMENT : versement du trajet #" + rideId
                    + " bloque en raison d'incidents graves ouverts : " + details);
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Versement gele : " + blockingIncidents.size()
                            + " incident(s) grave(s) non resolu(s) sur le trajet #" + rideId + " [" + details
                            + "]. Les fonds restent bloques en escrow jusqu'a cloture par l'administrateur.");
        }

        List<String> warnings = new ArrayList<>();
        if (!unresolvedIncidents.isEmpty()) {
            warnings.add(unresolvedIncidents.size() + " incident(s) mineur(s) (LOW/MEDIUM) signale(s) sur ce trajet");
        }

        String driverId = (ride.driverId() != null && !ride.driverId().isBlank())
                ? ride.driverId()
                : heldPayments.get(0).getRecipientId();
        String route = buildRouteLabel(ride.fromCity(), ride.toCity(), null);

        // 4. MS5 Avis & Reputation : determiner la commission plateforme selon le score de confiance conducteur
        TrustScoreDto trustScore = fetchTrustScoreGracefully(driverId);
        CommissionCalculator.CommissionTier tier = commissionCalculator.resolveDriverCommission(
                trustScore == null ? null : trustScore.score(),
                trustScore == null ? null : trustScore.reviewCount()
        );

        // 5. Liberer tous les paiements HELD et crediter le portefeuille conducteur
        Wallet driverWallet = walletService.getOrCreateForUpdate(driverId);
        BigDecimal totalGross = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalFees = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalNet = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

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
                    "Versement trajet #" + rideId + " (" + route + ") - reservation #" + p.getBookingId()
                            + " (commission " + tier.tierName() + ")",
                    "ride:" + rideId + ":booking:" + p.getBookingId()
            ));
        }
        driverWallet.setBalance(driverWallet.getBalance().add(totalNet).setScale(2, RoundingMode.HALF_UP));

        // 6. MS7 Notification (Node.js / Express) : notifier le conducteur et chaque passager
        boolean notificationSent = notifySettlement(rideId, route, driverId, totalNet, totalFees, tier, heldPayments);

        // 7. Publier PayoutReleasedEvent dans RabbitMQ
        eventProducer.publishPayoutReleased(new PayoutReleasedEvent(
                UUID.randomUUID().toString(),
                rideId,
                driverId,
                heldPayments.size(),
                totalGross,
                totalFees,
                totalNet,
                tier.rate(),
                Instant.now()
        ));

        return new RideSettlementResponse(
                rideId,
                route,
                driverId,
                trustScore == null ? null : trustScore.score(),
                trustScore == null ? null : trustScore.reviewCount(),
                tier.tierName(),
                tier.rate(),
                heldPayments.size(),
                totalGross,
                totalFees,
                totalNet,
                driverWallet.getBalance(),
                notificationSent,
                warnings,
                heldPayments.stream().map(PaymentResponse::from).toList()
        );
    }

    // =========================================================================
    // Helpers internes
    // =========================================================================

    private BigDecimal resolveAuthoritativeUnitPrice(RideDto ride, IndexTrajetDto indexRide, String stopCity) {
        if (stopCity != null && !stopCity.isBlank()) {
            String target = stopCity.trim();
            if (ride.stops() == null || ride.stops().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Le trajet #" + ride.id() + " ne comporte aucun arret intermediaire");
            }
            RideStopDto matchedStop = ride.stops().stream()
                    .filter(s -> s.city() != null && s.city().equalsIgnoreCase(target))
                    .findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Arret intermediaire '" + target + "' introuvable sur le trajet #" + ride.id()));
            if (matchedStop.priceFromStart() == null || matchedStop.priceFromStart().signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "Tarif invalide pour l'arret '" + target + "'");
            }
            return matchedStop.priceFromStart().setScale(2, RoundingMode.HALF_UP);
        }
        if (ride.pricePerSeat() != null && ride.pricePerSeat().signum() > 0) {
            return ride.pricePerSeat().setScale(2, RoundingMode.HALF_UP);
        }
        if (indexRide != null && indexRide.price() > 0) {
            return BigDecimal.valueOf(indexRide.price()).setScale(2, RoundingMode.HALF_UP);
        }
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Impossible de determiner le prix par place pour le trajet #" + ride.id());
    }

    private String resolveLoyaltyLevelGracefully(String userId) {
        try {
            LoyaltyAccountDto account = fideliteClient.getAccountByUser(userId);
            return (account != null && account.level() != null) ? account.level() : "BRONZE";
        } catch (FeignException ex) {
            // MS4 Fidelite renvoie 404 ou 500 ("Compte introuvable") si l'utilisateur n'a pas encore de compte fidelite
            log.info("Aucun compte fidelite actif pour {} (statut {}): niveau BRONZE applique par defaut",
                    userId, ex.status());
            return "BRONZE";
        }
    }

    private List<IncidentDto> fetchUnresolvedIncidentsForRide(Long rideId) {
        List<IncidentDto> result = new ArrayList<>();
        List<IncidentDto> open = callService("Incidents", () -> incidentsClient.findByStatus("OPEN"));
        List<IncidentDto> underReview = callService("Incidents", () -> incidentsClient.findByStatus("UNDER_REVIEW"));
        if (open != null) {
            open.stream().filter(i -> rideId.equals(i.tripId())).forEach(result::add);
        }
        if (underReview != null) {
            underReview.stream().filter(i -> rideId.equals(i.tripId())).forEach(result::add);
        }
        return result;
    }

    private TrustScoreDto fetchTrustScoreGracefully(String driverId) {
        try {
            return avisClient.getTrustScore(driverId);
        } catch (FeignException.NotFound ex) {
            log.info("Aucun score de confiance Avis pour le conducteur {} : commission STANDARD appliquee", driverId);
            return null;
        } catch (FeignException ex) {
            log.warn("Service Avis indisponible pour {} (statut {}) : commission STANDARD appliquee",
                    driverId, ex.status());
            return null;
        }
    }

    private boolean notifySettlement(Long rideId, String route, String driverId,
                                     BigDecimal totalNet, BigDecimal totalFees,
                                     CommissionCalculator.CommissionTier tier, List<Payment> settledPayments) {
        boolean allSent = true;
        try {
            notificationClient.createNotification(
                    "payout-driver-" + rideId + "-" + UUID.randomUUID(),
                    new CreateNotificationRequest(
                            driverId,
                            "PAYMENT_SUCCEEDED",
                            "Versement recu pour votre trajet #" + rideId,
                            "Vous avez recu " + totalNet + " TND pour le trajet " + route
                                    + " (" + settledPayments.size() + " passager(s), commission "
                                    + tier.tierName() + " : " + totalFees + " TND).",
                            String.valueOf(rideId)
                    )
            );
        } catch (RuntimeException ex) {
            log.warn("Impossible d'envoyer la notification directe conducteur via MS7 Notification: {}", ex.getMessage());
            allSent = false;
        }

        for (Payment p : settledPayments) {
            try {
                notificationClient.createNotification(
                        "payout-passenger-" + p.getId(),
                        new CreateNotificationRequest(
                                p.getWallet().getOwnerId(),
                                "PAYMENT_SUCCEEDED",
                                "Paiement finalise pour le trajet #" + rideId,
                                "Votre paiement de " + p.getAmount() + " TND pour le trajet " + route
                                        + " a ete verse au conducteur.",
                                String.valueOf(p.getBookingId())
                        )
                );
            } catch (RuntimeException ex) {
                log.warn("Notification directe passager {} echouee via MS7 Notification: {}",
                        p.getWallet().getOwnerId(), ex.getMessage());
                allSent = false;
            }
        }
        return allSent;
    }

    private double computeHoursBeforeDeparture(IndexTrajetDto ride) {
        if (ride == null || ride.departAt() == null) {
            return 0.0;
        }
        long minutes = Duration.between(LocalDateTime.now(), ride.departAt()).toMinutes();
        return minutes / 60.0;
    }

    private String buildRouteLabel(String fromCity, String toCity, String stopCity) {
        String from = fromCity == null ? "?" : fromCity;
        String to = (stopCity != null && !stopCity.isBlank()) ? stopCity.trim() : (toCity == null ? "?" : toCity);
        return from + " -> " + to;
    }

    private double roundTwoDecimals(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private <T> T callService(String serviceName, java.util.function.Supplier<T> call) {
        try {
            return call.get();
        } catch (FeignException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Ressource introuvable dans le microservice " + serviceName, ex);
        } catch (FeignException.Conflict ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Conflit metier signale par " + serviceName + " : " + ex.contentUTF8(), ex);
        } catch (FeignException ex) {
            String body = ex.contentUTF8();
            if (body != null && body.toLowerCase(Locale.ROOT).contains("introuvable")) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Ressource introuvable dans le microservice " + serviceName, ex);
            }
            if (body != null && body.toLowerCase(Locale.ROOT).contains("insuffisant")) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Operation refusee par " + serviceName + " : " + body, ex);
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Microservice " + serviceName + " indisponible ou en erreur (HTTP " + ex.status() + ")", ex);
        }
    }
}
