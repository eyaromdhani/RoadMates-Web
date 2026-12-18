package tn.esprit.autoloc.reservation.client.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

// Copie des seuls champs utiles de l'entité Ride du ms Trajets
public record RideDto(
        Long id,
        UUID driverId,
        String fromCity,
        String toCity,
        LocalDateTime departureDatetime,
        Integer seatsTotal,
        BigDecimal pricePerSeat,
        String status
) { }