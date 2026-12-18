package tn.esprit.autoloc.incidents.dto;

public record IncidentImpactResponse(
        String incidentId,
        Long tripId,
        String severity,
        String rideStatus,
        int confirmedReservations,
        int confirmedSeats,
        int pendingReservations,
        int pendingSeats,
        String recommendedAction
) {
}