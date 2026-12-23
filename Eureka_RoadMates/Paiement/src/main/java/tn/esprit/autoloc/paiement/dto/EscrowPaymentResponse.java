package tn.esprit.autoloc.paiement.dto;

import tn.esprit.autoloc.paiement.entity.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record EscrowPaymentResponse(
        UUID paymentId,
        Long bookingId,
        Long rideId,
        String route,
        String payerId,
        String driverId,
        int seats,
        BigDecimal unitPrice,
        BigDecimal grossAmount,
        String loyaltyLevel,
        BigDecimal discountRate,
        BigDecimal discountAmount,
        BigDecimal finalAmountCharged,
        PaymentStatus paymentStatus,
        String bookingStatus,
        BigDecimal remainingWalletBalance) { }
