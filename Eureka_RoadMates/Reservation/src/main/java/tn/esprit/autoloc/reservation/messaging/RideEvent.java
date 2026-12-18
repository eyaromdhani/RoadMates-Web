package tn.esprit.autoloc.reservation.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record RideEvent(
        UUID eventId,
        String type,
        Long rideId,
        UUID driverId,
        String fromCity,
        String toCity,
        LocalDateTime departureDatetime,
        LocalDateTime previousDepartureDatetime,
        Integer seatsTotal,
        BigDecimal pricePerSeat,
        String status,
        LocalDateTime occurredAt
) { }