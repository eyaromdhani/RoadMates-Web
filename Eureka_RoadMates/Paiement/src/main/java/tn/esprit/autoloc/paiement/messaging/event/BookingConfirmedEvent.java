package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record BookingConfirmedEvent(
        String eventId,
        @NotNull Long bookingId,
        @NotNull Long rideId,
        @NotBlank String passengerId,
        @NotBlank String driverId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        String description) { }
