package tn.esprit.autoloc.reservation.client.dto;

// Champs utiles de l'entité TrustScore du ms Avis
public record TrustScoreDto(String userId, double averageRating, int reviewCount, double score) { }