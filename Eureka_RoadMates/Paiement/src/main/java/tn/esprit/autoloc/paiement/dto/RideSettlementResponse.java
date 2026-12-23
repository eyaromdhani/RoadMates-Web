package tn.esprit.autoloc.paiement.dto;

import java.math.BigDecimal;
import java.util.List;

public record RideSettlementResponse(
        Long rideId,
        String route,
        String driverId,
        Double driverTrustScore,
        Integer driverReviewCount,
        String commissionTier,
        BigDecimal appliedCommissionRate,
        int paymentsSettledCount,
        BigDecimal totalGrossAmount,
        BigDecimal totalPlatformFee,
        BigDecimal totalNetPayoutToDriver,
        BigDecimal newDriverWalletBalance,
        boolean notificationSent,
        List<String> warnings,
        List<PaymentResponse> settledPayments) { }
