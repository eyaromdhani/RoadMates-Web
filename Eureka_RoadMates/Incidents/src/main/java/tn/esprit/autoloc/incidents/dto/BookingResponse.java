package tn.esprit.autoloc.incidents.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingResponse(
        Long id,
        RideReference ride,
        Long passengerId,
        Integer seats,
        String status
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RideReference(Long id) {
    }
}