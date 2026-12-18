package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import tn.esprit.autoloc.avis.entity.ReviewRight;

import java.util.Date;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReviewRightRequestDto {

    private String bookingId;

    @NotBlank(message = "L'identifiant du trajet est obligatoire")
    private String rideId;

    @NotBlank(message = "L'identifiant du reviewer est obligatoire")
    private String reviewerId;

    @NotBlank(message = "L'identifiant du reviewee est obligatoire")
    private String revieweeId;

    private Date expiresAt;

    public ReviewRight toEntity() {
        ReviewRight right = new ReviewRight();
        right.setBookingId(bookingId);
        right.setRideId(rideId);
        right.setReviewerId(reviewerId);
        right.setRevieweeId(revieweeId);
        right.setExpiresAt(expiresAt);
        return right;
    }
}
