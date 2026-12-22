package tn.esprit.autoloc.fidelite.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Publie par MS2 (Reservation) sur booking.cancelled (BookingEvent). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingCancelledEvent(String bookingId, String rideId, String passengerId) {
}