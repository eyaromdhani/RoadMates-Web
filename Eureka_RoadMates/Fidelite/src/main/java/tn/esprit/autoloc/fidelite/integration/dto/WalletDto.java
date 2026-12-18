package tn.esprit.autoloc.fidelite.integration.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/** Vue minimale du Wallet de MS3 (Paiement) : ownerId, balance, currency. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WalletDto(@JsonAlias({"ownerId", "owner_id"}) String userId,
                        String status, BigDecimal balance, String currency) {

    /**
     * Le Wallet de MS3 n'a pas de statut : un portefeuille existant est utilisable.
     * Si MS3 en expose un un jour, il devra valoir ACTIVE.
     */
    public boolean isActive() {
        return status == null || "ACTIVE".equalsIgnoreCase(status);
    }
}