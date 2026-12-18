package tn.esprit.autoloc.incidents.event;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.incidents.config.RabbitConfig;
import tn.esprit.autoloc.incidents.event.SosAlertCreatedEvent;
import tn.esprit.autoloc.incidents.event.IncidentReportedEvent;

@Component
public class IncidentRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;

    public IncidentRabbitPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishConfirmationChanged(String incidentId) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.COMMUNITY_QUEUE,
                new ConfirmationChangedEvent(incidentId));
    }

    public void publishSosAlertCreated(SosAlertCreatedEvent event) {
        rabbitTemplate.convertAndSend(RabbitConfig.SOS_QUEUE, event);
    }

    public void publishIncidentReported(String incidentId) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.PRIORITY_QUEUE,
                new IncidentReportedEvent(incidentId));
    }
}