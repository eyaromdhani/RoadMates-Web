package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.NotNull;

public record BookingCancelledEvent(
        String eventId,
        @NotNull Long bookingId,
        boolean cancelledByDriver,
        Double hoursBeforeDeparture,
        String reason) { }
