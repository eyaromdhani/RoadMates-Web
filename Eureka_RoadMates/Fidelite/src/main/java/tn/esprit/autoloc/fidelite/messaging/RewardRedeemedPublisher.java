package tn.esprit.autoloc.fidelite.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.esprit.autoloc.fidelite.config.MessagingProperties;
import tn.esprit.autoloc.fidelite.messaging.event.RewardRedeemedEvent;

/**
 * Fidelite -> MS3 : l'evenement n'est envoye qu'APRES le commit de la transaction d'echange,
 * pour ne jamais demander un credit Wallet pour un echange annule (rollback).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardRedeemedPublisher {
    private final RabbitTemplate rabbitTemplate;
    private final MessagingProperties props;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(RewardRedeemedEvent event) {
        try {
            rabbitTemplate.convertAndSend(props.getExchange(), props.getRouting().getRewardRedeemed(), event);
            log.info("RewardRedeemed publie : {} points -> {} DT pour {}", event.points(), event.amountDT(), event.userId());
        } catch (RuntimeException e) {
            // L'echange est deja commite : on journalise pour reprise manuelle (un outbox serait la solution complete).
            log.error("Echec de publication RewardRedeemed {} : {}", event.eventId(), e.getMessage(), e);
        }
    }
}
