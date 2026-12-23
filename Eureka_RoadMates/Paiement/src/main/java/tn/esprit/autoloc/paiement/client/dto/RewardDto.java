package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RewardDto(
        UUID id,
        String name,
        int pointsCost,
        BigDecimal creditAmountDT,
        boolean active) { }
