package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.BeforeEach;

class ReviewServiceTest {

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final ReviewRightRepository reviewRightRepository = mock(ReviewRightRepository.class);
    private final MongoTemplate mongoTemplate = mock(MongoTemplate.class);
    private final TrustScoreService trustScoreService = mock(TrustScoreService.class);
    private final AvisEventPublisher eventPublisher = mock(AvisEventPublisher.class);
    private final ReviewService service = new ReviewService(
            reviewRepository, reviewRightRepository, mongoTemplate, trustScoreService, eventPublisher);

    @BeforeEach
    void returnSavedReview() {
        when(reviewRepository.save(any(Review.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void refusesReviewWhenNoMatchingRightExists() {
        when(reviewRightRepository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1")).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.create(review()));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(mongoTemplate, never()).findAndModify(
                any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ReviewRight.class));
    }

    @Test
    void rejectsAlreadyUsedRightBeforeClaiming() {
        ReviewRight right = right();
        right.setStatus(RightStatus.USED);
        when(reviewRightRepository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1")).thenReturn(Optional.of(right));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.create(review()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(mongoTemplate, never()).findAndModify(
                any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ReviewRight.class));
    }

    @Test
    void marksExpiredRightAndReturnsGone() {
        ReviewRight right = right();
        right.setExpiresAt(new Date(System.currentTimeMillis() - 1_000));
        when(reviewRightRepository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1")).thenReturn(Optional.of(right));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.create(review()));

        assertEquals(HttpStatus.GONE, exception.getStatusCode());
        assertEquals(RightStatus.EXPIRED, right.getStatus());
        verify(reviewRightRepository).save(right);
        verify(mongoTemplate, never()).findAndModify(
                any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ReviewRight.class));
    }

    @Test
    void claimsRightSavesReviewAndRecalculatesTrustScore() {
        ReviewRight right = right();
        when(reviewRightRepository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1")).thenReturn(Optional.of(right));
        when(mongoTemplate.findAndModify(
                any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(ReviewRight.class)))
                .thenReturn(right);

        Review saved = service.create(review());

        assertEquals("ride-1", saved.getRideId());
        assertEquals("reviewer-1", saved.getReviewerId());
        assertEquals(5, saved.getRating());
        verify(reviewRepository).save(saved);
        verify(eventPublisher).publishReviewCreated(saved);
        verify(trustScoreService).recalculate("reviewee-1");
    }

    private Review review() {
        Review review = new Review();
        review.setRideId("ride-1");
        review.setReviewerId("reviewer-1");
        review.setRevieweeId("reviewee-1");
        review.setRating(5);
        return review;
    }

    private ReviewRight right() {
        ReviewRight right = new ReviewRight();
        right.setId("right-1");
        right.setRideId("ride-1");
        right.setReviewerId("reviewer-1");
        right.setRevieweeId("reviewee-1");
        right.setStatus(RightStatus.PENDING);
        right.setExpiresAt(new Date(System.currentTimeMillis() + 60_000));
        return right;
    }
}
