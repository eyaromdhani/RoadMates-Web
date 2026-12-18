package tn.esprit.autoloc.incidents.listener;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.incidents.client.AvisClient;
import tn.esprit.autoloc.incidents.config.RabbitConfig;
import tn.esprit.autoloc.incidents.dto.TrustScoreResponse;
import tn.esprit.autoloc.incidents.entity.Incident;
import tn.esprit.autoloc.incidents.event.ConfirmationChangedEvent;
import tn.esprit.autoloc.incidents.repository.IncidentConfirmationRepository;
import tn.esprit.autoloc.incidents.repository.IncidentRepository;

import java.time.LocalDateTime;

@Component
public class CommunityAssessmentListener {

    private static final Logger log =
            LoggerFactory.getLogger(CommunityAssessmentListener.class);

    private final IncidentRepository incidentRepository;
    private final IncidentConfirmationRepository confirmationRepository;
    private final AvisClient avisClient;

    public CommunityAssessmentListener(
            IncidentRepository incidentRepository,
            IncidentConfirmationRepository confirmationRepository,
            AvisClient avisClient) {
        this.incidentRepository = incidentRepository;
        this.confirmationRepository = confirmationRepository;
        this.avisClient = avisClient;
    }

    @RabbitListener(queues = RabbitConfig.COMMUNITY_QUEUE)
    public void assess(ConfirmationChangedEvent event) {
        Incident incident = incidentRepository.findById(event.incidentId())
                .orElse(null);

        if (incident == null) {
            log.warn("Incident {} supprimé avant son évaluation communautaire",
                    event.incidentId());
            return;
        }

        TrustScoreResponse trustScore = null;
        if (incident.getReporterId() != null) {
            try {
                trustScore = avisClient.findTrustScore(
                        incident.getReporterId().toString());
            } catch (FeignException.NotFound e) {
                log.info("Aucun profil Avis pour le déclarant {}",
                        incident.getReporterId());
            } catch (FeignException e) {
                log.error("Échec de l'appel à Avis pour l'incident {}",
                        event.incidentId(), e);
                throw e;
            }
        }

        Double score = trustScore == null ? null : trustScore.score();
        int required = score == null ? 4
                : score >= 80 ? 2
                : score >= 50 ? 3
                : 4;

        long confirmations =
                confirmationRepository.countByIncidentIdAndConfirmed(
                        event.incidentId(), true);
        long contestations =
                confirmationRepository.countByIncidentIdAndConfirmed(
                        event.incidentId(), false);

        String assessment = "PENDING";
        if (confirmations >= required && confirmations > contestations) {
            assessment = "CONFIRMED";
        } else if (contestations >= required && contestations > confirmations) {
            assessment = "CONTESTED";
        }

        incident.setCommunityAssessment(assessment);
        incident.setRequiredConfirmations(required);
        incident.setConfirmations(confirmations);
        incident.setContestations(contestations);
        incident.setUpdatedAt(LocalDateTime.now());
        incidentRepository.save(incident);

        log.info("Évaluation communautaire de l'incident {} : {}",
                event.incidentId(), assessment);
    }
}