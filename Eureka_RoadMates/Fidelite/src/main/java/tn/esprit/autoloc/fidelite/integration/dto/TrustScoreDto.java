package tn.esprit.autoloc.fidelite.integration.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Vue minimale du TrustScore de MS5 (Avis & Reputation). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrustScoreDto(String userId, Double averageRating, Integer reviewCount) {
}
