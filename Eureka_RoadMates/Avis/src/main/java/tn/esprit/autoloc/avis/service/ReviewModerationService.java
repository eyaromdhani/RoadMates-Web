package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.client.NotificationBridge;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.repository.ReviewRepository;

import java.util.Date;

@Service
@RequiredArgsConstructor
public class ReviewModerationService {

    private final ReviewRepository reviewRepository;
    private final TrustScoreService trustScoreService;
    private final NotificationBridge notificationBridge;

    /**
     * F2 : contestation d'un avis par la personne évaluée.
     * Exclut l'avis du TrustScore, recalcule la réputation et notifie l'auteur via le MS Notification.
     */
    public Review report(String reviewId, String requesterId, String reason) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Review introuvable : " + reviewId));

        if (requesterId != null && !requesterId.isBlank()
                && !requesterId.equals(review.getRevieweeId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Seul l'utilisateur évalué peut contester cet avis");
        }
        if (review.isReported()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cet avis a déjà été contesté");
        }

        review.setReported(true);
        review.setReportReason(reason.trim());
        review.setReportedAt(new Date());
        Review saved = reviewRepository.save(review);

        // Recalculer le score sans l'avis contesté
        trustScoreService.recalculate(saved.getRevieweeId());

        // Notifier l'auteur de l'avis de la mise en examen
        notificationBridge.send(
                saved.getReviewerId(),
                "REVIEW_REPORTED",
                "Un de vos avis a été contesté",
                "Votre avis sur le trajet " + saved.getRideId() + " est en cours de vérification. Motif : " + saved.getReportReason(),
                saved.getId());

        return saved;
    }
}
