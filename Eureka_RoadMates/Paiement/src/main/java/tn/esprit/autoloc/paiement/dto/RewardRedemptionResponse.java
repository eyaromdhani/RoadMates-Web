package tn.esprit.autoloc.paiement.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RewardRedemptionResponse(
        UUID walletId,
        String ownerId,
        UUID rewardId,
        String rewardName,
        int pointsSpent,
        BigDecimal creditedAmount,
        BigDecimal newWalletBalance,
        String loyaltyLevel,
        UUID loyaltyEventId,
        UUID transactionId) { }
