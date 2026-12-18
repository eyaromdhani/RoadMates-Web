package tn.esprit.autoloc.avis.messaging.event;

public record TrustScoreUpdatedEvent(String eventId, String userId, double score,
                                     double averageRating, int reviewCount, String level, String occurredAt,
                                     int eventVersion) {
}