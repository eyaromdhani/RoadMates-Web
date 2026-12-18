package tn.esprit.autoloc.incidents.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TrustScoreResponse(
        String userId,
        Double averageRating,
        Integer reviewCount,
        Double score
) {
}