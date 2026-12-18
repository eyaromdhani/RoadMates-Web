package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.Date;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewRightMaintenanceService {

    private final ReviewRightRepository reviewRightRepository;
    private final AvisEventPublisher eventPublisher;

    @Value("${reviews.reminder-hours-before:24}")
    private int reminderHoursBefore;

    @Scheduled(fixedDelayString = "${reviews.scheduler.delay-ms:3600000}",
            initialDelayString = "${reviews.scheduler.initial-delay-ms:60000}")
    public void scheduledRun() {
        run();
    }

    public Map<String, Integer> run() {
        Date now = new Date();

        // 1. Droits expirés
        List<ReviewRight> expired = reviewRightRepository
                .findByStatusAndExpiresAtBefore(RightStatus.PENDING, now);
        expired.forEach(r -> r.setStatus(RightStatus.EXPIRED));
        reviewRightRepository.saveAll(expired);

        // 2. Rappels pour les droits qui expirent bientôt (un seul rappel par droit)
        Date limit = new Date(now.getTime() + reminderHoursBefore * 3_600_000L);
        List<ReviewRight> toRemind = reviewRightRepository
                .findByStatusAndExpiresAtBetweenAndReminderSentFalse(RightStatus.PENDING, now, limit);

        int reminded = 0;
        for (ReviewRight right : toRemind) {
            // Le rappel n'est marqué envoyé que si la publication a réussi
            if (eventPublisher.publishReviewReminder(right)) {
                right.setReminderSent(true);
                reviewRightRepository.save(right);
                reminded++;
            }
        }

        log.info("Maintenance des droits : {} expiré(s), {} rappel(s) publié(s)", expired.size(), reminded);
        return Map.of("expired", expired.size(), "reminded", reminded);
    }
}