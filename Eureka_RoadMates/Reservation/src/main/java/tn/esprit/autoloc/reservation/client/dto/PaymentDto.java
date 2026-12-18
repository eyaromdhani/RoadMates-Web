package tn.esprit.autoloc.reservation.client.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// Réponse du ms Paiement
public record PaymentDto(UUID id, UUID walletId, String recipientId, BigDecimal amount,
                         String status, String description, Instant createdAt) { }