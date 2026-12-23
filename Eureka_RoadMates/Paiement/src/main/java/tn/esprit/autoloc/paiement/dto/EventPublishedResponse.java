package tn.esprit.autoloc.paiement.dto;

import java.time.Instant;

public record EventPublishedResponse(
        String eventId,
        String exchange,
        String routingKey,
        String targetQueue,
        String status,
        Instant publishedAt) { }
