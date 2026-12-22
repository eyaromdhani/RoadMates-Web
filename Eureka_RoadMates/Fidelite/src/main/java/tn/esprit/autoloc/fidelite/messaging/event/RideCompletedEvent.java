package tn.esprit.autoloc.fidelite.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Publie par MS1 (Trajets) sur ride.completed (RideEvents.Completed) : "Fidelite attribue les points".
 * rideId est un Long cote Trajets : Jackson le convertit en String.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RideCompletedEvent(String eventId, String rideId, String driverId, List<String> passengerIds) {
}