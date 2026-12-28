package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.client.NotificationBridge;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.repository.ReviewRepository;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewModerationService {

    private final ReviewRepository reviewRepository;
    private final TrustScoreService trustScoreService;
    private final NotificationBridge notificationBridge;

    public List<Review> getReported() {
        return reviewRepository.findByReportedTrue();
    }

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

    /**
     * Décision administrateur sur un avis contesté :
     * - approve=true  : la contestation est validée, l'avis est supprimé.
     * - approve=false : la contestation est refusée, l'avis est rétabli dans le score.
     */
    public Review resolveReport(String reviewId, boolean approve) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Review introuvable : " + reviewId));

        if (!review.isReported()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cet avis n'est pas en attente de modération");
        }

        if (approve) {
            reviewRepository.deleteById(reviewId);
            trustScoreService.recalculate(review.getRevieweeId());

            notificationBridge.send(
                    review.getRevieweeId(),
                    "REVIEW_REPORTED",
                    "Contestation validée",
                    "Votre contestation a été acceptée : l'avis sur le trajet " + review.getRideId() + " a été supprimé.",
                    review.getId());
            notificationBridge.send(
                    review.getReviewerId(),
                    "REVIEW_REPORTED",
                    "Avis retiré après modération",
                    "Votre avis sur le trajet " + review.getRideId() + " a été supprimé suite à une contestation validée.",
                    review.getId());
            return review;
        }

        review.setReported(false);
        review.setReportReason(null);
        review.setReportedAt(null);
        Review restored = reviewRepository.save(review);
        trustScoreService.recalculate(restored.getRevieweeId());

        notificationBridge.send(
                restored.getRevieweeId(),
                "REVIEW_REPORTED",
                "Contestation refusée",
                "Après vérification, l'avis sur le trajet " + restored.getRideId() + " a été maintenu.",
                restored.getId());
        notificationBridge.send(
                restored.getReviewerId(),
                "REVIEW_REPORTED",
                "Avis maintenu",
                "Votre avis sur le trajet " + restored.getRideId() + " a été vérifié et rétabli.",
                restored.getId());

        return restored;
    }
}
