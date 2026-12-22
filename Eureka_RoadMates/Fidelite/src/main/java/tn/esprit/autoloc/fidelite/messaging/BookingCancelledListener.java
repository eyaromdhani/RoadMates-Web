package tn.esprit.autoloc.fidelite.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.fidelite.service.RideParticipantService;

/** MS2 -> Fidelite : un passager qui annule n'est plus participant, donc ne gagne plus de points sur ce trajet. */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingCancelledListener {
    private final RideParticipantService participants;

    @RabbitListener(queues = RabbitConfig.BOOKING_CANCELLED_QUEUE)
    public void onBookingCancelled(BookingCancelledEvent event) {
        if (event.rideId() == null || event.passengerId() == null) {
            throw new IllegalArgumentException("BookingCancelled invalide (rideId/passengerId manquant) : " + event);
        }
        participants.unregisterPassenger(event.rideId(), event.passengerId());
        log.info("BookingCancelled traite : passager {} retire du trajet {}", event.passengerId(), event.rideId());
    }
}