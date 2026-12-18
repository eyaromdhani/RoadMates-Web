package tn.esprit.autoloc.avis.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RideIndexDto {
    private String id;
    private String driverId;
    private String driverUuid;
    private String departure;
    private String arrival;
    private String departAt;
    private Double price;
    private Integer seatsLeft;
}