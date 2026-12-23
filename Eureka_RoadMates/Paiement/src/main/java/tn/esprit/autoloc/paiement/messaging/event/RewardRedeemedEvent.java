package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record RewardRedeemedEvent(
        String eventId,
        @NotBlank String userId,
        UUID rewardId,
        String rewardName,
        int pointsSpent,
        @NotNull @DecimalMin("0.01") BigDecimal creditAmountDT) { }
