package tn.esprit.autoloc.incidents.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RideResponse(Long id, UUID driverId, String status) {
}