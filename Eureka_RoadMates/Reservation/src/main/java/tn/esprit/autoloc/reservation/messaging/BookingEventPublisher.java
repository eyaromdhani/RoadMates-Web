package tn.esprit.autoloc.reservation.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tn.esprit.autoloc.reservation.entity.Reservation;

@Component
public class BookingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingEventPublisher.class);
    private final RabbitTemplate rabbitTemplate;

    public BookingEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(String routingKey, Reservation r, String reason) {
        BookingEvent event = BookingEvent.of(routingKey, r, reason);   // photo de l'état actuel

        Runnable send = () -> {
            try {
                rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event);
                log.info("Événement publié [{}] réservation #{}", routingKey, r.getId());
            } catch (AmqpException e) {
                log.error("Publication impossible [{}] réservation #{} : {}", routingKey, r.getId(), e.getMessage());
            }
        };

        // Envoi uniquement APRÈS la validation en base (pas de message pour une transaction annulée)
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