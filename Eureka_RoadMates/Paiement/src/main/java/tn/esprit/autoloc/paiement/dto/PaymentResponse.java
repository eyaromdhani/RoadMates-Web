package tn.esprit.autoloc.paiement.dto;

import tn.esprit.autoloc.paiement.entity.Payment;
import tn.esprit.autoloc.paiement.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        UUID walletId,
        Long bookingId,
        Long rideId,
        String recipientId,
        BigDecimal amount,
        BigDecimal originalAmount,
        BigDecimal discountAmount,
        BigDecimal platformFee,
        BigDecimal netDriverAmount,
        BigDecimal refundedAmount,
        PaymentStatus status,
        String description,
        String failureReason,
        Instant createdAt) {
    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getWallet().getId(),
                payment.getBookingId(),
                payment.getRideId(),
                payment.getRecipientId(),
                payment.getAmount(),
                payment.getOriginalAmount(),
                payment.getDiscountAmount(),
                payment.getPlatformFee(),
                payment.getNetDriverAmount(),
                payment.getRefundedAmount(),
                payment.getStatus(),
                payment.getDescription(),
                payment.getFailureReason(),
                payment.getCreatedAt()
        );
    }
}
