package tn.esprit.autoloc.avis.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.client.dto.BookingDto;
import tn.esprit.autoloc.avis.client.dto.RideIndexDto;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReviewRightServiceTest {

    @Test
    void createsRightsForBothParticipantsOnlyAfterCompletedBooking() {
        ReviewRightRepository repository = mock(ReviewRightRepository.class);
        ReservationClient reservationClient = mock(ReservationClient.class);
        InterServiceCallExecutor callExecutor = mock(InterServiceCallExecutor.class);
        ReviewRightService service = new ReviewRightService(
                repository, reservationClient, mock(TrajetsClient.class), callExecutor);
        ReflectionTestUtils.setField(service, "completedStatus", "TERMINEE");
        BookingDto booking = booking("TERMINEE");
        when(reservationClient.getBooking("booking-1")).thenReturn(booking);
        when(repository.findByRideIdAndReviewerIdAndRevieweeId(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
        when(repository.save(any(ReviewRight.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(2)).get())
                .when(callExecutor).execute(anyString(), anyString(), any(Supplier.class));

        List<ReviewRight> created = service.createFromBooking("booking-1");

        assertEquals(2, created.size());
        assertEquals(RightStatus.PENDING, created.get(0).getStatus());
        assertEquals("passenger-1", created.get(0).getReviewerId());
        assertEquals("driver-uuid-1", created.get(0).getRevieweeId());
        assertEquals("driver-uuid-1", created.get(1).getReviewerId());
        assertEquals("passenger-1", created.get(1).getRevieweeId());
        assertEquals("ride-1", created.get(0).getRideId());
        verify(repository, org.mockito.Mockito.times(2)).save(any(ReviewRight.class));
    }

    @Test
    void refusesToCreateRightsForBookingThatIsNotCompleted() {
        ReviewRightRepository repository = mock(ReviewRightRepository.class);
        ReservationClient reservationClient = mock(ReservationClient.class);
        InterServiceCallExecutor callExecutor = mock(InterServiceCallExecutor.class);
        ReviewRightService service = new ReviewRightService(
                repository, reservationClient, mock(TrajetsClient.class), callExecutor);
        ReflectionTestUtils.setField(service, "completedStatus", "TERMINEE");
        BookingDto booking = booking("EN_ATTENTE");
        when(reservationClient.getBooking("booking-1")).thenReturn(booking);
        doAnswer(invocation -> ((Supplier<?>) invocation.getArgument(2)).get())
                .when(callExecutor).execute(anyString(), anyString(), any(Supplier.class));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.createFromBooking("booking-1"));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(repository, org.mockito.Mockito.never())
                .save(any(ReviewRight.class));
    }

    private BookingDto booking(String status) {
        RideIndexDto ride = new RideIndexDto();
        ride.setId("ride-1");
        ride.setDriverUuid("driver-uuid-1");
        BookingDto booking = new BookingDto();
        booking.setId("booking-1");
        booking.setRide(ride);
        booking.setPassengerId("passenger-1");
        booking.setStatus(status);
        return booking;
    }
}
