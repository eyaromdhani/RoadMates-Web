package tn.esprit.autoloc.avis.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingCancelledEvent(String eventId, String bookingId, String reason, String cancelledAt,
                                    Integer eventVersion) {
}