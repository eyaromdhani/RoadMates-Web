package tn.esprit.autoloc.trajets.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Réponse de Avis : GET /users/{id}/trust-score */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TrustScoreDto(String userId, double averageRating, int reviewCount, double score) { }
