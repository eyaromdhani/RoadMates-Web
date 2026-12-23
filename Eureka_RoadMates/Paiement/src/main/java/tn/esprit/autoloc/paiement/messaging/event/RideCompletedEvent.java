package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RideCompletedEvent(
        String eventId,
        @NotNull Long rideId,
        @NotBlank String driverId,
        String fromCity,
        String toCity,
        Double driverTrustScore,
        Integer driverReviewCount,
        Boolean hasActiveHighIncident) { }
