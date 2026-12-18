package tn.esprit.autoloc.trajets.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.trajets.service.RideSafetyService;
import tn.esprit.autoloc.trajets.service.RideSeatsService;

@Component
@RequiredArgsConstructor
public class RideEventListener {

    private final RideSeatsService seatsService;
    private final RideSafetyService safetyService;

    @RabbitListener(queues = RabbitConfig.BOOKING_QUEUE)
    public void onBooking(InboundEvents.Booking event,
                          @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        seatsService.apply(routingKey, event);
    }

    @RabbitListener(queues = RabbitConfig.INCIDENT_QUEUE)
    public void onIncident(InboundEvents.Incident event,
                           @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey) {
        safetyService.apply(routingKey, event);
    }
}
