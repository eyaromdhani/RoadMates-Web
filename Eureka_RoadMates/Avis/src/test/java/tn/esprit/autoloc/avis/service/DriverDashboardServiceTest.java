package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.client.dto.BookingDto;
import tn.esprit.autoloc.avis.client.dto.RideDto;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.TrustScoreRepository;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DriverDashboardServiceTest {

    @Test
    void fetchesReservationsInParallelAndCountsOnlyConfiguredStatuses() throws Exception {
        TrajetsClient trajetsClient = mock(TrajetsClient.class);
        ReservationClient reservationClient = mock(ReservationClient.class);
        InterServiceCallExecutor callExecutor = mock(InterServiceCallExecutor.class);
        ReviewRepository reviewRepository = mock(ReviewRepository.class);
        TrustScoreRepository trustScoreRepository = mock(TrustScoreRepository.class);
        ThreadPoolExecutor dashboardExecutor = new ThreadPoolExecutor(
                2, 2, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(2));
        CountDownLatch reservationsStarted = new CountDownLatch(2);

        RideDto firstRide = ride("ride-1");
        RideDto secondRide = ride("ride-2");
        when(trajetsClient.getRidesByDriver("driver-1")).thenReturn(List.of(firstRide, secondRide));
        when(reservationClient.getBookingsByRide("ride-1")).thenAnswer(invocation -> {
            reservationsStarted.countDown();
            assertTrue(reservationsStarted.await(2, TimeUnit.SECONDS));
            return List.of(
                    booking("TERMINEE", 2),
                    booking("EN_ATTENTE", 3),
                    booking("ANNULEE", 4),
                    booking(null, 5));
        });
        when(reservationClient.getBookingsByRide("ride-2")).thenAnswer(invocation -> {
            reservationsStarted.countDown();
            assertTrue(reservationsStarted.await(2, TimeUnit.SECONDS));
            return List.of(booking("CONFIRMEE", 1));
        });
        when(reviewRepository.findByRideIdInAndRevieweeId(List.of("ride-1", "ride-2"), "driver-1"))
                .thenReturn(List.of(review("ride-1", 5)));
        when(trustScoreRepository.findById("driver-1")).thenReturn(java.util.Optional.empty());
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(2)).get())
                .when(callExecutor).execute(anyString(), anyString(), any(Supplier.class));

        DriverDashboardService service = new DriverDashboardService(
                trajetsClient,
                reservationClient,
                callExecutor,
                reviewRepository,
                trustScoreRepository,
                dashboardExecutor);
        ReflectionTestUtils.setField(service, "countedStatuses",
                List.of("TERMINEE", "CONFIRMEE", "CONFIRMED", "COMPLETED"));

        try {
            var dashboard = service.getDashboard("driver-1");

            assertEquals(2, dashboard.getTotalRides());
            assertEquals(3, dashboard.getTotalSeatsBooked());
            assertEquals(1, dashboard.getTotalReviews());
            assertEquals(2, dashboard.getRides().get(0).getSeatsBooked());
            assertEquals(1, dashboard.getRides().get(1).getSeatsBooked());
            verify(reviewRepository).findByRideIdInAndRevieweeId(List.of("ride-1", "ride-2"), "driver-1");
        } finally {
            dashboardExecutor.shutdownNow();
        }
    }

    private RideDto ride(String id) {
        RideDto ride = new RideDto();
        ride.setId(id);
        ride.setSeatsTotal(4);
        return ride;
    }

    private BookingDto booking(String status, int seats) {
        BookingDto booking = new BookingDto();
        booking.setStatus(status);
        booking.setSeats(seats);
        return booking;
    }

    private Review review(String rideId, int rating) {
        Review review = new Review();
        review.setRideId(rideId);
        review.setRevieweeId("driver-1");
        review.setRating(rating);
        return review;
    }
}
