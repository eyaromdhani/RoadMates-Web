package tn.esprit.autoloc.avis.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "trust_scores")
public class TrustScore {

    @Id
    private String userId;
    private double averageRating;
    private double rawAverageRating;
    private int reviewCount;
    private double score;
    private Date updatedAt;

    public TrustScore(String userId, double averageRating, int reviewCount, double score, Date updatedAt) {
        this.userId = userId;
        this.averageRating = averageRating;
        this.rawAverageRating = averageRating;
        this.reviewCount = reviewCount;
        this.score = score;
        this.updatedAt = updatedAt;
    }
}