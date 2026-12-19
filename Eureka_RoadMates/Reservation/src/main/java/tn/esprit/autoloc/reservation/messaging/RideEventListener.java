package tn.esprit.autoloc.reservation.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.reservation.service.ReservationService;

@Component
public class RideEventListener {

    private static final Logger log = LoggerFactory.getLogger(RideEventListener.class);
    private final ReservationService service;

    public RideEventListener(ReservationService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.RIDE_EVENTS_QUEUE)
    public void onRideEvent(RideEvent event,
                            @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        log.info("Événement reçu [{}] trajet #{}", routingKey, event.rideId());
        switch (routingKey) {
            case "ride.cancelled" -> service.onRideCancelled(event);
            case "ride.updated" -> service.onRideUpdated(event);
            case "ride.completed" -> service.onRideCompleted(event);
            default -> log.warn("Événement ignoré : {}", routingKey);
        }
    }
}