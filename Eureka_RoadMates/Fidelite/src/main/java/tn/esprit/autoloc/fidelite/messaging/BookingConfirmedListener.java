package tn.esprit.autoloc.fidelite.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.entity.Role;
import tn.esprit.autoloc.fidelite.messaging.event.BookingConfirmedEvent;
import tn.esprit.autoloc.fidelite.service.RideParticipantService;

/** MS2 -> Fidelite : alimente RideParticipant, base de toute attribution de points ulterieure. */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingConfirmedListener {
    private final RideParticipantService participants;

    @RabbitListener(queues = RabbitConfig.BOOKING_CONFIRMED_QUEUE)
    public void onBookingConfirmed(BookingConfirmedEvent event) {
        if (event.rideId() == null || event.passengerId() == null) {
            throw new IllegalArgumentException("BookingConfirmed invalide (rideId/passengerId manquant) : " + event);
        }
        participants.register(event.rideId(), event.passengerId(), Role.PASSENGER);
        if (event.driverId() != null) {
            participants.register(event.rideId(), event.driverId(), Role.DRIVER);
        }
        log.info("BookingConfirmed traite : trajet {} / passager {}", event.rideId(), event.passengerId());
    }
}
