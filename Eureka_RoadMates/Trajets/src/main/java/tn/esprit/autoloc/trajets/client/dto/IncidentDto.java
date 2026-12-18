package tn.esprit.autoloc.trajets.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Extrait d'un incident renvoyé par Incidents : GET /incidents */
@JsonIgnoreProperties(ignoreUnknown = true)
public record IncidentDto(String id, String type, String severity, String status, Long tripId) { }
