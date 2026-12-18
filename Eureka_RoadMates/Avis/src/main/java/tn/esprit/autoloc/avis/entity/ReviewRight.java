package tn.esprit.autoloc.avis.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.Date;

@Data
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(
        name = "uniq_review_right_ride_reviewer_reviewee",
        def = "{'rideId': 1, 'reviewerId': 1, 'revieweeId': 1}",
        unique = true)
@Document(collection = "review_rights")
public class ReviewRight {

    @Id
    private String id;
    private String bookingId;
    private String rideId;
    private String reviewerId;
    private String revieweeId;
    private RightStatus status;
    private Date createdAt;
    private Date expiresAt;
    private boolean reminderSent;
}