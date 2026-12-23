package tn.esprit.autoloc.paiement.messaging.event;

import java.math.BigDecimal;
import java.time.Instant;

public record PayoutReleasedEvent(
        String eventId,
        Long rideId,
        String driverId,
        int paymentsSettled,
        BigDecimal totalGrossAmount,
        BigDecimal totalPlatformFee,
        BigDecimal totalNetPayout,
        BigDecimal commissionRate,
        Instant occurredAt) { }
