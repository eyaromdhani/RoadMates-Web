package tn.esprit.autoloc.avis.messaging.event;

public record ReviewCreatedEvent(String eventId, String reviewId, String rideId,
                                 String reviewerId, String revieweeId, int rating, String occurredAt,
                                 int eventVersion) {
}