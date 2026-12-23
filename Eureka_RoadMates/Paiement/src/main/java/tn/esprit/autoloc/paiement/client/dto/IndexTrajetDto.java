package tn.esprit.autoloc.paiement.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@JsonIgnoreProperties(ignoreUnknown = true)
public record IndexTrajetDto(
        Long id,
        Long driverId,
        String departure,
        String arrival,
        LocalDateTime departAt,
        double price,
        int seatsLeft,
        Long trajetId) {   // identifiant du trajet dans MS1 Trajets (id = cle interne de Reservation)

    public IndexTrajetDto(Long id, Long driverId, String departure, String arrival,
                          LocalDateTime departAt, double price, int seatsLeft) {
        this(id, driverId, departure, arrival, departAt, price, seatsLeft, null);
    }

    public Long officialRideId() {
        return trajetId != null ? trajetId : id;
    }
}
