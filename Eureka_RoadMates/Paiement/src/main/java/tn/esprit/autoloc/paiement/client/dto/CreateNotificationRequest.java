package tn.esprit.autoloc.paiement.client.dto;

public record CreateNotificationRequest(
        String userId,
        String type,
        String title,
        String content,
        String refId) { }
