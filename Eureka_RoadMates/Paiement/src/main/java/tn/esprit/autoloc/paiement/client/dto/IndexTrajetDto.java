package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IndexTrajetDto(
        Long id,
        Long driverId,
        String departure,
        String arrival,
        LocalDateTime departAt,
        double price,
        int seatsLeft) { }
