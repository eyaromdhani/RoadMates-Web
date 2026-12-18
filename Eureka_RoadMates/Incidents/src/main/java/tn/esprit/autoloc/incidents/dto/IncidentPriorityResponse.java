package tn.esprit.autoloc.incidents.dto;

public record IncidentPriorityResponse(
        String incidentId,
        Long tripId,
        String severity,
        String rideStatus,
        int confirmedPassengers,
        int confirmedSeats,
        int pendingReservations,
        int pendingSeats,
        String credibilityLevel,
        String communityAssessment,
        int priorityScore,
        String priorityLevel,
        String recommendedAction
) {}