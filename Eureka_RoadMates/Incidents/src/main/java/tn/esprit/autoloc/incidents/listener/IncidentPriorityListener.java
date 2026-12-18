package tn.esprit.autoloc.incidents.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.incidents.config.RabbitConfig;
import tn.esprit.autoloc.incidents.dto.IncidentPriorityResponse;
import tn.esprit.autoloc.incidents.entity.Incident;
import tn.esprit.autoloc.incidents.event.IncidentReportedEvent;
import tn.esprit.autoloc.incidents.repository.IncidentRepository;
import tn.esprit.autoloc.incidents.service.IncidentService;

import java.time.LocalDateTime;

@Component
public class IncidentPriorityListener {

    private static final Logger log =
            LoggerFactory.getLogger(IncidentPriorityListener.class);

    private final IncidentRepository incidentRepository;
    private final IncidentService incidentService;

    public IncidentPriorityListener(
            IncidentRepository incidentRepository,
            IncidentService incidentService) {
        this.incidentRepository = incidentRepository;
        this.incidentService = incidentService;
    }

    @RabbitListener(queues = RabbitConfig.PRIORITY_QUEUE)
    public void analyze(IncidentReportedEvent event) {
        Incident incident = incidentRepository.findById(event.incidentId())
                .orElse(null);

        if (incident == null) {
            log.warn("Incident {} introuvable pour l'analyse de priorité",
                    event.incidentId());
            return;
        }

        if ("READY".equals(incident.getPriorityAnalysisStatus())) {
            return;
        }

        IncidentPriorityResponse result =
                incidentService.analyzePriority(event.incidentId());

        incident.setPriorityScore(result.priorityScore());
        incident.setPriorityLevel(result.priorityLevel());
        incident.setPriorityRecommendedAction(result.recommendedAction());
        incident.setPriorityAnalysisStatus("READY");
        incident.setPriorityAnalyzedAt(LocalDateTime.now());

        incidentRepository.save(incident);
        log.info("Priorité calculée pour l'incident {} : {}",
                event.incidentId(), result.priorityLevel());
    }
}