package tn.esprit.autoloc.paiement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calcul des remises fidelite (MS4 Fidelite) et des commissions dynamiques basees sur le score
 * de confiance conducteur (MS5 Avis & Reputation).
 */
@Component
public class CommissionCalculator {

    private final BigDecimal standardFeeRate;
    private final BigDecimal silverDiscount;
    private final BigDecimal goldDiscount;

    public CommissionCalculator(
            @Value("${paiement.platform-fee-rate:0.10}") BigDecimal standardFeeRate,
            @Value("${paiement.loyalty-discount.SILVER:0.05}") BigDecimal silverDiscount,
            @Value("${paiement.loyalty-discount.GOLD:0.10}") BigDecimal goldDiscount) {
        this.standardFeeRate = standardFeeRate;
        this.silverDiscount = silverDiscount;
        this.goldDiscount = goldDiscount;
    }

    public BigDecimal loyaltyDiscountRate(String loyaltyLevel) {
        if (loyaltyLevel == null) {
            return BigDecimal.ZERO;
        }
        return switch (loyaltyLevel.trim().toUpperCase()) {
            case "GOLD" -> goldDiscount;
            case "SILVER" -> silverDiscount;
            default -> BigDecimal.ZERO;
        };
    }

    public BigDecimal applyDiscount(BigDecimal grossAmount, BigDecimal discountRate) {
        BigDecimal discount = grossAmount.multiply(discountRate).setScale(2, RoundingMode.HALF_UP);
        if (discount.compareTo(grossAmount) > 0) {
            return grossAmount.setScale(2, RoundingMode.HALF_UP);
        }
        return discount;
    }

    public CommissionTier resolveDriverCommission(Double trustScore, Integer reviewCount) {
        if (trustScore == null || reviewCount == null || reviewCount < 3) {
            return new CommissionTier(standardFeeRate, "STANDARD");
        }
        if (trustScore >= 95.0 && reviewCount >= 5) {
            return new CommissionTier(new BigDecimal("0.03"), "PLATINUM_DRIVER");
        }
        if (trustScore >= 85.0) {
            return new CommissionTier(new BigDecimal("0.05"), "TRUSTED_DRIVER");
        }
        if (trustScore < 50.0) {
            return new CommissionTier(new BigDecimal("0.15"), "HIGH_RISK_DRIVER");
        }
        return new CommissionTier(standardFeeRate, "STANDARD");
    }

    public BigDecimal computeFee(BigDecimal grossAmount, BigDecimal commissionRate) {
        return grossAmount.multiply(commissionRate).setScale(2, RoundingMode.HALF_UP);
    }

    public record CommissionTier(BigDecimal rate, String tierName) { }
}
