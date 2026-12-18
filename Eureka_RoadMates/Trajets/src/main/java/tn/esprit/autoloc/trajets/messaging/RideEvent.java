package tn.esprit.autoloc.trajets.messaging;

import tn.esprit.autoloc.trajets.entity.Ride;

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
) {
    public static RideEvent of(String type, Ride r, LocalDateTime previousDeparture) {
        return new RideEvent(UUID.randomUUID(), type, r.getId(), r.getDriverId(),
                r.getFromCity(), r.getToCity(), r.getDepartureDatetime(), previousDeparture,
                r.getSeatsTotal(), r.getPricePerSeat(), r.getStatus(), LocalDateTime.now());
    }
}