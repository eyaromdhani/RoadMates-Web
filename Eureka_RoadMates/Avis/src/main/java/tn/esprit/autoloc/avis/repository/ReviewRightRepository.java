package tn.esprit.autoloc.avis.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;

import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface ReviewRightRepository extends MongoRepository<ReviewRight, String> {
    Optional<ReviewRight> findByRideIdAndReviewerIdAndRevieweeId(String rideId, String reviewerId, String revieweeId);
    List<ReviewRight> findByReviewerId(String reviewerId);
    List<ReviewRight> findByStatus(RightStatus status);
    List<ReviewRight> findByRideIdAndStatus(String rideId, RightStatus status);
    List<ReviewRight> findByBookingIdAndStatus(String bookingId, RightStatus status);
    List<ReviewRight> findByStatusAndExpiresAtBefore(RightStatus status, Date date);
    List<ReviewRight> findByStatusAndExpiresAtBetweenAndReminderSentFalse(RightStatus status, Date from, Date to);
}