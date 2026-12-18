package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;
import tn.esprit.autoloc.avis.client.dto.VehicleDto;

@Data
@Builder
public class RideReliabilityDto {
    private String rideId;
    private String fromCity;
    private String toCity;
    private String departure;
    private String rideStatus;
    private String driverId;
    private VehicleDto vehicle;
    private Double trustScore;
    private Double averageRating;
    private int reviewCount;
    private String level;
}