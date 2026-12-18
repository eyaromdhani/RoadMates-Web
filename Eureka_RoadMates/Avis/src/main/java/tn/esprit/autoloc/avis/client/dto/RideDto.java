package tn.esprit.autoloc.avis.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RideDto {
    private String id;
    private String driverId;
    private String vehicleId;
    private String fromCity;
    private String toCity;
    private String departureDatetime;
    private Integer seatsTotal;
    private Double pricePerSeat;
    private String status;
}