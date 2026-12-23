package tn.esprit.autoloc.paiement.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.paiement.dto.*;
import tn.esprit.autoloc.paiement.service.PaymentService;
import tn.esprit.autoloc.paiement.service.PaymentSyncOrchestrationService;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@Tag(name = "Payments", description = "CRUD paiements, escrow de reservation, annulation/remboursement et reglement de fin de trajet")
public class PaymentController {
    private final PaymentService service;
    private final PaymentSyncOrchestrationService orchestrationService;

    public PaymentController(PaymentService service, PaymentSyncOrchestrationService orchestrationService) {
        this.service = service;
        this.orchestrationService = orchestrationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse pay(@RequestHeader("X-User-Id") String ownerId,
                               @Valid @RequestBody CreatePaymentRequest request) {
        return PaymentResponse.from(service.pay(ownerId, request));
    }

    @GetMapping
    public List<PaymentResponse> history(@RequestHeader("X-User-Id") String ownerId) {
        return service.history(ownerId).stream().map(PaymentResponse::from).toList();
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse get(@RequestHeader("X-User-Id") String ownerId,
                               @PathVariable UUID paymentId) {
        return PaymentResponse.from(service.get(ownerId, paymentId));
    }

    @GetMapping("/rides/{rideId}")
    @Operation(summary = "Lister les paiements associes a un trajet donne")
    public List<PaymentResponse> byRide(@PathVariable Long rideId) {
        return service.findByRide(rideId).stream().map(PaymentResponse::from).toList();
    }

    @PutMapping("/{paymentId}")
    public PaymentResponse update(@RequestHeader("X-User-Id") String ownerId,
                                  @PathVariable UUID paymentId,
                                  @Valid @RequestBody UpdatePaymentRequest request) {
        return PaymentResponse.from(service.update(ownerId, paymentId, request));
    }

    @DeleteMapping("/{paymentId}")
    public PaymentResponse refund(@RequestHeader("X-User-Id") String ownerId,
                                  @PathVariable UUID paymentId) {
        return PaymentResponse.from(service.refund(ownerId, paymentId));
    }

    /**
     * [Sync 1 MS : Paiement -> Reservation]
     * Annule une reservation et applique la politique de remboursement horaire RoadMates
     * (100% >= 24h ou annulation conducteur, 50%/50% entre 2h et 24h, compensation conducteur < 2h).
     */
    @PostMapping("/bookings/{bookingId}/cancel-refund")
    @Operation(summary = "[Sync 1 MS : Reservation] Annuler une reservation avec remboursement selon politique horaire")
    public CancellationRefundResponse cancelAndRefund(
            @RequestHeader("X-User-Id") String ownerId,
            @PathVariable Long bookingId,
            @Valid @RequestBody(required = false) CancelBookingRefundRequest request) {
        return orchestrationService.cancelAndRefundBooking(ownerId, bookingId, request);
    }

    /**
     * [Sync 3 MS : Paiement -> Reservation + Trajets + Fidelite]
     * Verifie la reservation, le tarif autoritaire (et arret intermediaire) dans Trajets,
     * applique la remise fidelite (BRONZE/SILVER/GOLD), bloque les fonds en escrow (HELD)
     * et confirme la reservation.
     */
    @PostMapping("/bookings/{bookingId}/escrow")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "[Sync 3 MS : Reservation + Trajets + Fidelite] Bloquer le paiement en escrow et confirmer la reservation")
    public EscrowPaymentResponse payBookingEscrow(
            @RequestHeader("X-User-Id") String ownerId,
            @PathVariable Long bookingId,
            @Valid @RequestBody(required = false) EscrowPaymentRequest request) {
        return orchestrationService.payBookingWithEscrow(ownerId, bookingId, request);
    }

    /**
     * [Sync 4 MS : Paiement -> Trajets + Incidents + Avis + Notification]
     * Verifie la fin du trajet, gele le versement en cas d'incident HIGH/CRITICAL ouvert,
     * calcule une commission dynamique selon le score de confiance conducteur,
     * credite le conducteur et notifie les participants.
     */
    @PostMapping("/rides/{rideId}/settle")
    @Operation(summary = "[Sync 4 MS : Trajets + Incidents + Avis + Notification] Regler les paiements escrow d'un trajet termine")
    public RideSettlementResponse settleRide(@PathVariable Long rideId) {
        return orchestrationService.settleCompletedRide(rideId);
    }
}
