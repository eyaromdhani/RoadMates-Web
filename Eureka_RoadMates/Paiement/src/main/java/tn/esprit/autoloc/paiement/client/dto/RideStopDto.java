package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RideStopDto(
        Long id,
        String city,
        Integer stopOrder,
        BigDecimal priceFromStart) { }
