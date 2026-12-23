package tn.esprit.autoloc.paiement.dto;

import tn.esprit.autoloc.paiement.entity.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record CancellationRefundResponse(
        UUID paymentId,
        Long bookingId,
        Long rideId,
        PaymentStatus paymentStatus,
        BigDecimal originalPaidAmount,
        int refundPercentage,
        BigDecimal refundedToPassenger,
        BigDecimal compensatedToDriver,
        BigDecimal platformFeeRetained,
        double hoursBeforeDeparture,
        String policyApplied,
        String bookingStatus,
        BigDecimal updatedPassengerBalance) { }
