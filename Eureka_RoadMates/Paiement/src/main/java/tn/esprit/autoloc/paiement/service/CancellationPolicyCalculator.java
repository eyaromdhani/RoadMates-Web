package tn.esprit.autoloc.paiement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Politique d'annulation progressive RoadMates :
 * - Annulation par le conducteur -> 100% rembourse au passager
 * - >= 24h avant le depart        -> 100% rembourse au passager
 * - Entre 2h et 24h avant depart  -> 50% rembourse au passager, 50% compense (conducteur net + commission plateforme)
 * - < 2h avant depart (no-show)   -> 0% rembourse au passager, compensation conducteur (hors commission plateforme)
 */
@Component
public class CancellationPolicyCalculator {

    private final BigDecimal platformFeeRate;

    public CancellationPolicyCalculator(
            @Value("${paiement.platform-fee-rate:0.10}") BigDecimal platformFeeRate) {
        this.platformFeeRate = platformFeeRate;
    }

    public CancellationOutcome evaluate(BigDecimal paidAmount, boolean cancelledByDriver, double hoursBeforeDeparture) {
        BigDecimal total = paidAmount.setScale(2, RoundingMode.HALF_UP);

        if (cancelledByDriver) {
            return new CancellationOutcome(
                    100,
                    total,
                    BigDecimal.ZERO.setScale(2),
                    BigDecimal.ZERO.setScale(2),
                    "DRIVER_CANCELLATION_FULL_REFUND"
            );
        }

        if (hoursBeforeDeparture >= 24.0) {
            return new CancellationOutcome(
                    100,
                    total,
                    BigDecimal.ZERO.setScale(2),
                    BigDecimal.ZERO.setScale(2),
                    "EARLY_CANCELLATION_24H_PLUS_FULL_REFUND"
            );
        }

        if (hoursBeforeDeparture >= 2.0) {
            BigDecimal passengerRefund = total.multiply(new BigDecimal("0.50")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal retained = total.subtract(passengerRefund).setScale(2, RoundingMode.HALF_UP);
            BigDecimal platformFee = retained.multiply(platformFeeRate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal driverComp = retained.subtract(platformFee).setScale(2, RoundingMode.HALF_UP);
            return new CancellationOutcome(
                    50,
                    passengerRefund,
                    driverComp,
                    platformFee,
                    "LATE_CANCELLATION_2H_TO_24H_HALF_REFUND"
            );
        }

        BigDecimal platformFee = total.multiply(platformFeeRate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal driverComp = total.subtract(platformFee).setScale(2, RoundingMode.HALF_UP);
        return new CancellationOutcome(
                0,
                BigDecimal.ZERO.setScale(2),
                driverComp,
                platformFee,
                "NO_SHOW_UNDER_2H_DRIVER_COMPENSATED"
        );
    }

    public record CancellationOutcome(
            int refundPercentage,
            BigDecimal passengerRefund,
            BigDecimal driverCompensation,
            BigDecimal platformFee,
            String policyCode) { }
}
