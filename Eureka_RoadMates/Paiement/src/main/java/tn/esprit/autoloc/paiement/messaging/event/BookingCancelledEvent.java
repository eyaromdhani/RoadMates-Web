package tn.esprit.autoloc.paiement.messaging.event;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record BookingCancelledEvent(
        String eventId,
        @NotNull Long bookingId,
        boolean cancelledByDriver,
        Double hoursBeforeDeparture,
        String reason,
        UUID paymentId,
        String passengerId,
        Long rideId) {

    public BookingCancelledEvent(String eventId, Long bookingId, boolean cancelledByDriver,
                                 Double hoursBeforeDeparture, String reason) {
        this(eventId, bookingId, cancelledByDriver, hoursBeforeDeparture, reason, null, null, null);
    }
}
