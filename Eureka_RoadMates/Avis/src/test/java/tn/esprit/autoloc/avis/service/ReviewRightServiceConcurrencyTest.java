package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewRightServiceConcurrencyTest {

    @Test
    void mapsUniqueIndexViolationToConflictWhenConcurrentRequestsCreateSameRight() {
        ReviewRightRepository repository = mock(ReviewRightRepository.class);
        ReviewRightService service = new ReviewRightService(
                repository, mock(ReservationClient.class), mock(TrajetsClient.class),
                mock(InterServiceCallExecutor.class));
        ReviewRight right = new ReviewRight();
        right.setRideId("ride-1");
        right.setReviewerId("reviewer-1");
        right.setRevieweeId("reviewee-1");

        when(repository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1")).thenReturn(Optional.empty());
        when(repository.save(any(ReviewRight.class))).thenThrow(new DuplicateKeyException("duplicate"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.create(right));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }
}
