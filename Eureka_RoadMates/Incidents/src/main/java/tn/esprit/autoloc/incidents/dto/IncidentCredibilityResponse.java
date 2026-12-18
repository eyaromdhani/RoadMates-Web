package tn.esprit.autoloc.incidents.dto;

public record IncidentCredibilityResponse(
        String incidentId,
        Long reporterId,
        Double trustScore,
        Integer reviewCount,
        String credibilityLevel,
        int requiredConfirmations,
        long confirmations,
        long contestations,
        String communityAssessment
) {
}