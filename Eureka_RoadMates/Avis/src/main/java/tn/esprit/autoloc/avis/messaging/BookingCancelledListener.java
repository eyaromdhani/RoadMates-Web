package tn.esprit.autoloc.avis.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.avis.entity.ProcessedEvent;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.avis.repository.ProcessedEventRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCancelledListener {

    private final ReviewRightRepository reviewRightRepository;
    private final ProcessedEventRepository processedEventRepository;

    @RabbitListener(queues = MessagingConstants.BOOKING_CANCELLED_QUEUE)
    public void onBookingCancelled(BookingCancelledEvent event) {
        if (event == null || isBlank(event.eventId()) || isBlank(event.bookingId())) {
            throw new IllegalArgumentException("Message booking.cancelled invalide : eventId et bookingId sont obligatoires");
        }
        if (event.eventVersion() != null && event.eventVersion() != MessagingConstants.EVENT_VERSION) {
            throw new IllegalArgumentException(
                    "Version booking.cancelled non prise en charge : " + event.eventVersion());
        }

        String receiptId = "booking.cancelled:" + event.eventId();
        if (processedEventRepository.existsById(receiptId)) {
            log.info("Événement booking.cancelled déjà traité : {}", event.eventId());
            return;
        }

        List<ReviewRight> pending = reviewRightRepository
                .findByBookingIdAndStatus(event.bookingId(), RightStatus.PENDING);
        pending.forEach(r -> r.setStatus(RightStatus.CANCELLED));
        reviewRightRepository.saveAll(pending);

        try {
            processedEventRepository.save(new ProcessedEvent(
                    receiptId, event.eventId(), "booking.cancelled", Instant.now()));
        } catch (DuplicateKeyException e) {
            log.info("Événement booking.cancelled traité concurremment : {}", event.eventId());
            return;
        }

        log.info("booking.cancelled (event {}) : {} droit(s) passé(s) à CANCELLED pour la réservation {}",
                event.eventId(), pending.size(), event.bookingId());
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}