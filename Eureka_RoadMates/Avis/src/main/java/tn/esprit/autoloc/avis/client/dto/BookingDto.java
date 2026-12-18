package tn.esprit.autoloc.avis.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingDto {
    private String id;
    private RideIndexDto ride;
    private String passengerId;
    private Integer seats;
    private String status;

    // La réservation du MS Réservation contient le trajet complet (objet imbriqué)
    @JsonIgnore
    public String getRideId() {
        return ride == null ? null : ride.getId();
    }

    @JsonIgnore
    public String getDriverId() {
        return ride == null ? null : ride.getDriverUuid();
    }
}