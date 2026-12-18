package tn.esprit.autoloc.reservation.client.dto;

import java.math.BigDecimal;

// Corps attendu par POST /payments du ms Paiement
public record PaymentRequestDto(String recipientId, BigDecimal amount, String description) { }