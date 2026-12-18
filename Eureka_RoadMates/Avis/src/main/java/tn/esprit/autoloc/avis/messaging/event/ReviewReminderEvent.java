package tn.esprit.autoloc.avis.messaging.event;

public record ReviewReminderEvent(String eventId, String rightId, String bookingId,
                                  String rideId, String reviewerId, String expiresAt, int eventVersion) {
}