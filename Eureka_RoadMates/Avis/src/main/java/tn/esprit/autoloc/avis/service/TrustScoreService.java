package tn.esprit.autoloc.avis.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.TrustScore;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.TrustScoreRepository;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TrustScoreService {

    private final TrustScoreRepository trustScoreRepository;
    private final ReviewRepository reviewRepository;
    private final AvisEventPublisher eventPublisher;

    @Value("${reviews.low-reputation-threshold:40}")
    private double lowReputationThreshold;

    @Value("${reviews.reputation.prior-average:3.5}")
    private double priorAverage;

    @Value("${reviews.reputation.prior-weight:3}")
    private double priorWeight;

    @Value("${reviews.reputation.half-life-days:365}")
    private long halfLifeDays;

    @PostConstruct
    void validateReputationConfiguration() {
        if (priorAverage < 1 || priorAverage > 5) {
            throw new IllegalStateException("reviews.reputation.prior-average doit être compris entre 1 et 5");
        }
        if (priorWeight <= 0) {
            throw new IllegalStateException("reviews.reputation.prior-weight doit être strictement positif");
        }
        if (halfLifeDays <= 0) {
            throw new IllegalStateException("reviews.reputation.half-life-days doit être strictement positif");
        }
    }

    // READ
    public TrustScore getByUserId(String userId) {
        return trustScoreRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "TrustScore introuvable pour l'utilisateur " + userId));
    }

    public List<TrustScore> getAll() {
        return trustScoreRepository.findAll();
    }

    // CREATE / UPDATE : recalcul à partir des avis reçus
    public TrustScore recalculate(String userId) {
        return recalculate(userId, false);
    }

    @Scheduled(cron = "${reviews.reputation.recalculation-cron:0 0 3 * * *}")
    public void recalculateScoresAfterAging() {
        trustScoreRepository.findAll().forEach(score -> recalculate(score.getUserId(), true));
    }

    private TrustScore recalculate(String userId, boolean publishOnlyIfChanged) {
        List<Review> reviews = reviewRepository.findByRevieweeId(userId).stream()
                .filter(review -> !review.isReported())
                .toList();

        TrustScore existing = trustScoreRepository.findById(userId).orElse(null);
        TrustScore ts;
        if (existing == null) {
            ts = new TrustScore();
            ts.setUserId(userId);
        } else {
            ts = existing;
        }

        int previousCount = existing == null ? -1 : existing.getReviewCount();
        double previousAverage = existing == null ? 0.0 : existing.getAverageRating();
        double previousScore = existing == null ? 0.0 : existing.getScore();
        int count = reviews.size();
        double avg = calculateAverage(reviews, new Date());
        double rawAvg = reviews.isEmpty()
                ? 0.0
                : reviews.stream().mapToInt(Review::getRating).average().orElse(0.0);

        ts.setReviewCount(count);
        ts.setRawAverageRating(Math.round(rawAvg * 100.0) / 100.0);
        ts.setAverageRating(Math.round(avg * 100.0) / 100.0);
        ts.setScore(Math.round((avg / 5.0) * 100.0 * 100.0) / 100.0);
        ts.setUpdatedAt(new Date());

        boolean changed = existing == null
                || previousCount != ts.getReviewCount()
                || Double.compare(previousAverage, ts.getAverageRating()) != 0
                || Double.compare(previousScore, ts.getScore()) != 0;
        TrustScore saved = trustScoreRepository.save(ts);

        if (!publishOnlyIfChanged || changed) {
            eventPublisher.publishTrustScoreUpdated(saved, TrustLevel.of(saved));
            if (saved.getReviewCount() > 0 && saved.getScore() < lowReputationThreshold) {
                eventPublisher.publishReputationLow(saved);
            }
        }

        return saved;
    }

    private double calculateAverage(List<Review> reviews, Date now) {
        if (reviews.isEmpty()) {
            return 0.0;
        }

        double weightedRating = priorAverage * priorWeight;
        double totalWeight = priorWeight;
        double halfLifeMillis = halfLifeDays * 24.0 * 60 * 60 * 1000;

        for (Review review : reviews) {
            Date createdAt = review.getCreatedAt();
            double weight = 1.0;
            if (createdAt != null) {
                long ageMillis = Math.max(0L, now.getTime() - createdAt.getTime());
                weight = Math.pow(0.5, ageMillis / halfLifeMillis);
            }
            weightedRating += review.getRating() * weight;
            totalWeight += weight;
        }

        return weightedRating / totalWeight;
    }

    // DELETE
    public void delete(String userId) {
        if (!trustScoreRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "TrustScore introuvable");
        }
        trustScoreRepository.deleteById(userId);
    }
}