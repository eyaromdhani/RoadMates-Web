package tn.esprit.autoloc.fidelite.integration.dto;

import java.math.BigDecimal;

/** Corps de POST /wallets/me/deposit chez MS3 (Paiement) : AmountRequest(amount, description). */
public record DepositRequest(BigDecimal amount, String description) {
}