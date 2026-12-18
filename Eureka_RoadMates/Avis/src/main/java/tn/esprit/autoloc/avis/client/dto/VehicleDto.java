package tn.esprit.autoloc.avis.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class VehicleDto {
    private String id;
    private String brand;
    private String model;
    private String color;
    private String plateNumber;
    private Integer seatsCount;
}