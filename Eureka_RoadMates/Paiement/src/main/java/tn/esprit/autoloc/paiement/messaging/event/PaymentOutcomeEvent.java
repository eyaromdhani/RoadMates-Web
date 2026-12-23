package tn.esprit.autoloc.paiement.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentOutcomeEvent(
        String eventId,
        UUID paymentId,
        Long bookingId,
        Long rideId,
        String payerId,
        String driverId,
        BigDecimal amount,
        String status,
        String reason,
        Instant occurredAt) { }
