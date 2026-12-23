package tn.esprit.autoloc.paiement.dto;

import jakarta.validation.constraints.Size;

public record EscrowPaymentRequest(
        @Size(max = 60) String stopCity,
        @Size(max = 500) String description,
        @Size(max = 120) String idempotencyKey) { }
