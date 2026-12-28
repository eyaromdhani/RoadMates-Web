package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import tn.esprit.autoloc.avis.entity.Review;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReviewUpdateDto {

    @Min(value = 1, message = "La note minimale est 1")
    @Max(value = 5, message = "La note maximale est 5")
    private int rating;

    private String comment;

    public Review toEntity() {
        Review review = new Review();
        review.setRating(rating);
        review.setComment(comment);
        return review;
    }
}
