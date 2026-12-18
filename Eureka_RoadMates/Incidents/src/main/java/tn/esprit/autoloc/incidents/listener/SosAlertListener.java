package tn.esprit.autoloc.incidents.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.incidents.config.RabbitConfig;
import tn.esprit.autoloc.incidents.entity.SosAlert;
import tn.esprit.autoloc.incidents.entity.SosStatus;
import tn.esprit.autoloc.incidents.event.SosAlertCreatedEvent;
import tn.esprit.autoloc.incidents.repository.SosAlertRepository;

import java.time.LocalDateTime;

@Component
public class SosAlertListener {

    private static final Logger log =
            LoggerFactory.getLogger(SosAlertListener.class);

    private final SosAlertRepository repository;

    public SosAlertListener(SosAlertRepository repository) {
        this.repository = repository;
    }

    @RabbitListener(queues = RabbitConfig.SOS_QUEUE)
    public void process(SosAlertCreatedEvent event) {
        SosAlert alert = repository.findById(event.alertId())
                .orElse(null);

        if (alert == null) {
            log.warn("Alerte SOS {} introuvable; traitement ignoré",
                    event.alertId());
            return;
        }

        if (alert.getStatus() != SosStatus.ACTIVE) {
            log.info("Alerte SOS {} déjà traitée avec le statut {}",
                    alert.getId(), alert.getStatus());
            return;
        }

        alert.setStatus(SosStatus.IN_PROGRESS);
        alert.setUpdatedAt(LocalDateTime.now());
        repository.save(alert);

        log.info("Alerte SOS {} prise en charge en arrière-plan",
                alert.getId());
    }
}