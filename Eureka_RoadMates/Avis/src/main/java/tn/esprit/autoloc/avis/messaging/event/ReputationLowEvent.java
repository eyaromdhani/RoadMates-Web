package tn.esprit.autoloc.avis.messaging.event;

public record ReputationLowEvent(String eventId, String userId, double score,
                                 int reviewCount, String occurredAt, int eventVersion) {
}