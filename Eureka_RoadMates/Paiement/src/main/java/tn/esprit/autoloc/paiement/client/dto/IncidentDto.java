package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IncidentDto(
        String id,
        String type,
        String severity,
        String status,
        String description,
        Long tripId,
        Long reporterId) { }
