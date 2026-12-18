package tn.esprit.autoloc.avis.messaging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.autoloc.avis.entity.ProcessedEvent;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.avis.repository.ProcessedEventRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingCancelledListenerTest {

    @Mock
    private ReviewRightRepository reviewRightRepository;

    @Mock
    private ProcessedEventRepository processedEventRepository;

    @InjectMocks
    private BookingCancelledListener listener;

    @Test
    void processesCancellationAndStoresReceiptForLegacyVersionlessEvent() {
        BookingCancelledEvent event = new BookingCancelledEvent("event-1", "booking-1", "annulation", null, null);
        ReviewRight right = new ReviewRight();
        right.setStatus(RightStatus.PENDING);
        when(processedEventRepository.existsById("booking.cancelled:event-1")).thenReturn(false);
        when(reviewRightRepository.findByBookingIdAndStatus("booking-1", RightStatus.PENDING))
                .thenReturn(List.of(right));

        listener.onBookingCancelled(event);

        assertEquals(RightStatus.CANCELLED, right.getStatus());
        verify(reviewRightRepository).saveAll(List.of(right));
        verify(processedEventRepository).save(org.mockito.ArgumentMatchers.argThat(
                receipt -> receipt.getId().equals("booking.cancelled:event-1")
                        && receipt.getEventId().equals("event-1")
                        && receipt.getEventType().equals("booking.cancelled")));
    }

    @Test
    void skipsAlreadyProcessedEvent() {
        when(processedEventRepository.existsById("booking.cancelled:event-1")).thenReturn(true);

        listener.onBookingCancelled(new BookingCancelledEvent(
                "event-1", "booking-1", null, null, MessagingConstants.EVENT_VERSION));

        verify(reviewRightRepository, never())
                .findByBookingIdAndStatus("booking-1", RightStatus.PENDING);
        verify(processedEventRepository, never()).save(org.mockito.ArgumentMatchers.any(ProcessedEvent.class));
    }

    @Test
    void rejectsMissingEventIdSoItCanBeRetriedAndDeadLettered() {
        assertThrows(IllegalArgumentException.class, () -> listener.onBookingCancelled(
                new BookingCancelledEvent(" ", "booking-1", null, null, MessagingConstants.EVENT_VERSION)));

        verify(reviewRightRepository, never()).findByBookingIdAndStatus(
                "booking-1", RightStatus.PENDING);
    }

    @Test
    void rejectsUnsupportedEventVersion() {
        assertThrows(IllegalArgumentException.class, () -> listener.onBookingCancelled(
                new BookingCancelledEvent("event-1", "booking-1", null, null, 2)));

        verify(processedEventRepository, never()).existsById("booking.cancelled:event-1");
    }
}
