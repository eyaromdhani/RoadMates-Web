package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;
import tn.esprit.autoloc.avis.client.dto.VehicleDto;

@Data
@Builder
public class RankedRideDto {
    private String rideId;
    private String driverId;
    private String departure;
    private String arrival;
    private String departAt;
    private Double price;
    private Integer seatsLeft;
    private VehicleDto vehicle;
    private Double driverScore;
    private int reviewCount;
    private String level;
}