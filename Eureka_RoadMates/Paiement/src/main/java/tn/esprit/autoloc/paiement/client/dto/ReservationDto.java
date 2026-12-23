package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ReservationDto(
        Long id,
        IndexTrajetDto ride,
        Long passengerId,
        int seats,
        String status,
        LocalDateTime requestedAt) { }
