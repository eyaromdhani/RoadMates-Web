package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;
import tn.esprit.autoloc.avis.entity.ReviewRight;

import java.util.List;

@Data
@Builder
public class RideReviewClosureDto {
    private String rideId;
    private String rideStatus;
    private int rightsCreated;
    private int notificationsSent;
    private List<ReviewRight> rights;
}
