package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.TrustScore;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.TrustScoreRepository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrustScoreServiceTest {

    private final TrustScoreRepository trustScoreRepository = mock(TrustScoreRepository.class);
    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final AvisEventPublisher eventPublisher = mock(AvisEventPublisher.class);
    private final TrustScoreService service =
            new TrustScoreService(trustScoreRepository, reviewRepository, eventPublisher);

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "priorAverage", 3.5);
        ReflectionTestUtils.setField(service, "priorWeight", 3.0);
        ReflectionTestUtils.setField(service, "halfLifeDays", 365L);
        when(trustScoreRepository.findById(any())).thenReturn(Optional.empty());
        when(trustScoreRepository.save(any(TrustScore.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void smoothsSmallSamplesTowardPriorAverage() {
        Review review = reviewWithRatingAndAge(5, 0);
        when(reviewRepository.findByRevieweeId("user-1")).thenReturn(List.of(review));

        TrustScore score = service.recalculate("user-1");

        assertEquals(1, score.getReviewCount());
        assertEquals(3.88, score.getAverageRating(), 0.01);
        assertEquals(77.5, score.getScore(), 0.1);
    }

    @Test
    void reducesTheWeightOfOlderReviews() {
        when(reviewRepository.findByRevieweeId("recent-user"))
                .thenReturn(List.of(reviewWithRatingAndAge(5, -1)));
        when(reviewRepository.findByRevieweeId("old-user"))
                .thenReturn(List.of(reviewWithRatingAndAge(5, 365)));

        TrustScore recent = service.recalculate("recent-user");
        TrustScore old = service.recalculate("old-user");

        assertEquals(3.88, recent.getAverageRating(), 0.01);
        assertEquals(3.71, old.getAverageRating(), 0.02);
        org.junit.jupiter.api.Assertions.assertTrue(recent.getAverageRating() > old.getAverageRating());
    }

    @Test
    void keepsZeroForUsersWithoutReviews() {
        when(reviewRepository.findByRevieweeId("user-1")).thenReturn(List.of());

        TrustScore score = service.recalculate("user-1");

        assertEquals(0, score.getReviewCount());
        assertEquals(0.0, score.getAverageRating());
        assertEquals(0.0, score.getScore());
    }

    @Test
    void scheduledRecalculationPublishesWhenAgeChangesTheScore() {
        TrustScore existing = new TrustScore("user-1", 3.88, 1, 77.5, new Date());
        when(trustScoreRepository.findAll()).thenReturn(List.of(existing));
        when(trustScoreRepository.findById("user-1")).thenReturn(Optional.of(existing));
        when(reviewRepository.findByRevieweeId("user-1"))
                .thenReturn(List.of(reviewWithRatingAndAge(5, 365)));

        service.recalculateScoresAfterAging();

        verify(eventPublisher).publishTrustScoreUpdated(existing, TrustLevel.of(existing));
    }

    private Review reviewWithRatingAndAge(int rating, long ageDays) {
        Review review = new Review();
        review.setRating(rating);
        review.setCreatedAt(new Date(System.currentTimeMillis() - ageDays * 24L * 60 * 60 * 1000));
        return review;
    }
}
