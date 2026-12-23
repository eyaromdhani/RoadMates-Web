package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TrustScoreDto(
        String userId,
        double averageRating,
        int reviewCount,
        double score) { }
