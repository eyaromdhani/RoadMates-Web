package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RideDto(
        Long id,
        String driverId,
        String fromCity,
        String toCity,
        LocalDateTime departureDatetime,
        Integer seatsTotal,
        BigDecimal pricePerSeat,
        String status,
        List<RideStopDto> stops) { }
