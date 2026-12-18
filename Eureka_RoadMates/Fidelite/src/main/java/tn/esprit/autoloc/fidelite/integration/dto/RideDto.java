package tn.esprit.autoloc.fidelite.integration.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/** Vue minimale d'un trajet de MS1 (table rides). Les champs inconnus sont ignores. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RideDto(
        String id,
        @JsonAlias({"driver_id", "ownerId", "owner_id"}) String driverId,
        String status,
        @JsonAlias("from_city") String fromCity,
        @JsonAlias("to_city") String toCity,
        @JsonAlias("price_per_seat") BigDecimal pricePerSeat) {

    public String route() {
        return (fromCity == null || toCity == null) ? null : fromCity + " -> " + toCity;
    }
}
