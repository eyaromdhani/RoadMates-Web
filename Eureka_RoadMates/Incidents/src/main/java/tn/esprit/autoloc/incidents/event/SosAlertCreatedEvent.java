package tn.esprit.autoloc.incidents.event;

import java.time.LocalDateTime;

public record SosAlertCreatedEvent(
        String eventId,
        String alertId,
        Long userId,
        Long tripId,
        Double latitude,
        Double longitude,
        String message,
        LocalDateTime createdAt
) {
}