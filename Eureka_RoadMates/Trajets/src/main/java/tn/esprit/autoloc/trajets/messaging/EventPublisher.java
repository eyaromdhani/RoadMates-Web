package tn.esprit.autoloc.trajets.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Publie sur l'exchange roadmates.events, APRÈS le commit de la base (jamais d'événement pour une action annulée). */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventPublisher {

    private final RabbitTemplate rabbit;

    public void publish(String routingKey, Object payload) {
        Runnable send = () -> {
            try {
                rabbit.convertAndSend(RabbitConfig.EXCHANGE, routingKey, payload);
                log.info("Événement publié : {}", routingKey);
            } catch (AmqpException e) {
                log.error("Échec de publication de {} : {}", routingKey, e.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
