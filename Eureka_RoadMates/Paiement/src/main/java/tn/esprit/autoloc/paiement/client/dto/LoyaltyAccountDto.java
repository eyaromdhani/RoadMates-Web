package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LoyaltyAccountDto(
        UUID id,
        String userId,
        int pointsBalance,
        String level) { }
