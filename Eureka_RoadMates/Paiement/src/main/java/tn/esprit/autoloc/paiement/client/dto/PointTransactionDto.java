package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PointTransactionDto(
        UUID id,
        int points,
        String type,
        String rideId,
        UUID eventId,
        RewardDto reward,
        BigDecimal creditAmountDT,
        Instant createdAt) { }
