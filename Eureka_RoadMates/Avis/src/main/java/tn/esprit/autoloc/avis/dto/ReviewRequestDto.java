package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import tn.esprit.autoloc.avis.entity.Review;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReviewRequestDto {

    @NotBlank(message = "L'identifiant du trajet est obligatoire")
    private String rideId;

    @NotBlank(message = "L'identifiant du reviewer est obligatoire")
    private String reviewerId;

    @NotBlank(message = "L'identifiant du reviewee est obligatoire")
    private String revieweeId;

    @Min(value = 1, message = "La note minimale est 1")
    @Max(value = 5, message = "La note maximale est 5")
    private int rating;

    private String comment;

    public Review toEntity() {
        Review review = new Review();
        review.setRideId(rideId);
        review.setReviewerId(reviewerId);
        review.setRevieweeId(revieweeId);
        review.setRating(rating);
        review.setComment(comment);
        return review;
    }
}
