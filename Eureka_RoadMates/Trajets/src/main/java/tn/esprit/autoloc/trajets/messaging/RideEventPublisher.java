package tn.esprit.autoloc.trajets.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tn.esprit.autoloc.trajets.entity.Ride;

import java.time.LocalDateTime;

@Component
public class RideEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RideEventPublisher.class);
    private final RabbitTemplate rabbitTemplate;

    public RideEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(String routingKey, Ride ride, LocalDateTime previousDeparture) {
        RideEvent event = RideEvent.of(routingKey, ride, previousDeparture);
        Runnable send = () -> {
            try {
                rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event);
                log.info("Événement publié [{}] trajet #{}", routingKey, ride.getId());
            } catch (AmqpException e) {
                log.error("Publication impossible [{}] trajet #{} : {}", routingKey, ride.getId(), e.getMessage());
            }
        };
        // envoi seulement après la validation en base
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() { send.run(); }
            });
        } else {
            send.run();
        }
    }
}