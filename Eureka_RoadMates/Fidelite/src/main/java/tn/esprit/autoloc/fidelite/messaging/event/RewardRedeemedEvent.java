package tn.esprit.autoloc.fidelite.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

/** Publie par Fidelite apres un echange ; MS3 (Paiement) credite alors le Wallet de amountDT. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RewardRedeemedEvent(UUID eventId, String userId, int points,
                                  BigDecimal amountDT, String rewardId) {
}
