package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class DriverDashboardDto {
    private String driverId;
    private Double trustScore;
    private String level;
    private int totalRides;
    private int totalSeatsOffered;
    private int totalSeatsBooked;
    private double globalFillRate;
    private int totalReviews;
    private List<RideStatsDto> rides;
}