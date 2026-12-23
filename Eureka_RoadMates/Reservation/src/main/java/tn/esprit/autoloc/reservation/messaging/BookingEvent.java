package tn.esprit.autoloc.reservation.messaging;

import tn.esprit.autoloc.reservation.entity.Reservation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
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
        LocalDateTime occurredAt,
        UUID paymentId,               // paiement déjà débité en S3 : Paiement le relie, sans débiter à nouveau
        BigDecimal amount,
        boolean cancelledByDriver,
        Double hoursBeforeDeparture   // politique de remboursement côté Paiement
) {
    private static Double hoursBeforeDeparture(Reservation r) {
        if (r.getRide() == null || r.getRide().getDepartAt() == null) return null;
        return Duration.between(LocalDateTime.now(), r.getRide().getDepartAt()).toMinutes() / 60.0;
    }

    public static BookingEvent of(String type, Reservation r, String reason) {
        return new BookingEvent(
                UUID.randomUUID(), type, r.getId(), r.getId(),
                r.getRide() != null ? r.getRide().getTrajetId() : null,
                r.getRide() != null ? r.getRide().getDriverUuid() : null,
                r.getPassengerId(), r.getSeats(),
                r.getStatus().name(), reason, r.getExpiresAt(), LocalDateTime.now(),
                r.getPaymentId(),
                r.getAmountPaid() != null
                        ? BigDecimal.valueOf(r.getAmountPaid()).setScale(2, RoundingMode.HALF_UP) : null,
                r.getRide() != null && "CANCELLED".equalsIgnoreCase(r.getRide().getStatus()),
                hoursBeforeDeparture(r));
    }
}
