package tn.esprit.autoloc.reservation.messaging;

import tn.esprit.autoloc.reservation.entity.Reservation;

import java.time.LocalDateTime;
import java.util.UUID;

// Message publié sur RabbitMQ (eventId unique -> idempotence côté consommateurs)
public record BookingEvent(
        UUID eventId,
        String type,
        Long reservationId,
        Long bookingId,       // = reservationId (nom attendu par Trajets et Fidélité)
        Long rideId,          // id du trajet dans le ms Trajets
        UUID driverId,        // conducteur du trajet (Notification, Fidélité)
        Long passengerId,
        int seats,
        String status,
        String reason,
        LocalDateTime expiresAt,
        LocalDateTime occurredAt
) {
    public static BookingEvent of(String type, Reservation r, String reason) {
        return new BookingEvent(
                UUID.randomUUID(), type, r.getId(), r.getId(),
                r.getRide() != null ? r.getRide().getTrajetId() : null,
                r.getRide() != null ? r.getRide().getDriverUuid() : null,
                r.getPassengerId(), r.getSeats(),
                r.getStatus().name(), reason, r.getExpiresAt(), LocalDateTime.now());
    }
}
