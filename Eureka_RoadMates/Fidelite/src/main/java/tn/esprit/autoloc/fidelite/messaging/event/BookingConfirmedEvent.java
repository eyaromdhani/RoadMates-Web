package tn.esprit.autoloc.fidelite.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Publie par MS2 (Reservation) quand une reservation est confirmee. driverId est optionnel (MS1 fait foi). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingConfirmedEvent(UUID eventId, String bookingId, String rideId,
                                    String passengerId, String driverId, Integer seats) {
}
