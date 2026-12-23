package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record BookingConfirmedEvent(
        String eventId,
        @NotNull Long bookingId,
        @NotNull Long rideId,
        @NotBlank String passengerId,
        @NotBlank String driverId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String description,
        UUID paymentId) {   // renseigne si Reservation a deja debite le passager (POST /payments)

    public BookingConfirmedEvent(String eventId, Long bookingId, Long rideId, String passengerId,
                                 String driverId, BigDecimal amount, String description) {
        this(eventId, bookingId, rideId, passengerId, driverId, amount, description, null);
    }
}
