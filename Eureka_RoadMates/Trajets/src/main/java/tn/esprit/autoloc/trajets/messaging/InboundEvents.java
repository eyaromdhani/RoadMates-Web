package tn.esprit.autoloc.trajets.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Événements CONSOMMÉS par Trajets. Champs inconnus ignorés : les autres équipes peuvent en ajouter. */
public final class InboundEvents {
    private InboundEvents() { }

    /** booking.confirmed / booking.cancelled (publiés par Reservation). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Booking(String eventId, Long bookingId, Long rideId, String passengerId, int seats) { }

    /** incident.reported / incident.resolved (publiés par Incidents). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Incident(String eventId, String incidentId, Long tripId, String severity, String type) { }
}
