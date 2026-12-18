package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RideStatsDto {
    private String rideId;
    private String fromCity;
    private String toCity;
    private String departure;
    private int seatsTotal;
    private int seatsBooked;
    private double fillRate;
    private int reviewCount;
    private Double averageRating;
    private boolean flagged;
}