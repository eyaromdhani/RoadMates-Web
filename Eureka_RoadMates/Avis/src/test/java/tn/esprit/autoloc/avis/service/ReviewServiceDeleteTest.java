package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReviewServiceDeleteTest {

    private final ReviewRepository reviewRepository = mock(ReviewRepository.class);
    private final ReviewRightRepository reviewRightRepository = mock(ReviewRightRepository.class);
    private final TrustScoreService trustScoreService = mock(TrustScoreService.class);
    private final ReviewService service = new ReviewService(
            reviewRepository,
            reviewRightRepository,
            mock(MongoTemplate.class),
            trustScoreService,
            mock(AvisEventPublisher.class));

    @Test
    void deletingReviewDoesNotReleaseItsUsedRight() {
        Review review = new Review();
        review.setId("review-1");
        review.setRevieweeId("user-2");
        when(reviewRepository.findById("review-1")).thenReturn(Optional.of(review));

        service.delete("review-1");

        verify(reviewRepository).deleteById("review-1");
        verifyNoInteractions(reviewRightRepository);
        verify(trustScoreService).recalculate("user-2");
    }
}
