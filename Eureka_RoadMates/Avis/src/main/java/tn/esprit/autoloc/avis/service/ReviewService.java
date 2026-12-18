package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.AvisEventPublisher;
import tn.esprit.autoloc.avis.repository.ReviewRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ReviewRightRepository reviewRightRepository;
    private final MongoTemplate mongoTemplate;
    private final TrustScoreService trustScoreService;
    private final AvisEventPublisher eventPublisher;

    // CREATE
    public Review create(Review review) {
        // 1. Vérifier que le droit d'avis existe ("autorise")
        ReviewRight right = reviewRightRepository
                .findByRideIdAndReviewerIdAndRevieweeId(
                        review.getRideId(), review.getReviewerId(), review.getRevieweeId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Aucun droit de laisser un avis pour ce trajet"));

        // 2. Vérifier le statut et l'expiration
        if (right.getStatus() != RightStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le droit d'avis est déjà utilisé, expiré ou annulé");
        }
        if (right.getExpiresAt() != null && right.getExpiresAt().before(new Date())) {
            right.setStatus(RightStatus.EXPIRED);
            reviewRightRepository.save(right);
            throw new ResponseStatusException(HttpStatus.GONE, "Le droit d'avis a expiré");
        }

        // Réserver atomiquement le droit pour qu'un seul avis concurrent soit accepté.
        Date now = new Date();
        Criteria unexpired = new Criteria().orOperator(
                Criteria.where("expiresAt").exists(false),
                Criteria.where("expiresAt").is(null),
                Criteria.where("expiresAt").gt(now));
        Query claimQuery = new Query(new Criteria().andOperator(
                Criteria.where("_id").is(right.getId()),
                Criteria.where("status").is(RightStatus.PENDING),
                unexpired));
        ReviewRight claimedRight = mongoTemplate.findAndModify(
                claimQuery,
                Update.update("status", RightStatus.USED),
                FindAndModifyOptions.options().returnNew(false),
                ReviewRight.class);
        if (claimedRight == null) {
            ReviewRight current = reviewRightRepository.findById(right.getId()).orElse(right);
            if (current.getStatus() == RightStatus.PENDING
                    && current.getExpiresAt() != null
                    && current.getExpiresAt().before(now)) {
                current.setStatus(RightStatus.EXPIRED);
                reviewRightRepository.save(current);
                throw new ResponseStatusException(HttpStatus.GONE, "Le droit d'avis a expiré");
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le droit d'avis est déjà utilisé, expiré ou annulé");
        }

        // Enregistrer l'avis après avoir acquis le droit de manière atomique.
        review.setId(null);
        review.setCreatedAt(now);
        Review saved;
        try {
            saved = reviewRepository.save(review);
        } catch (RuntimeException e) {
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(right.getId())
                            .and("status").is(RightStatus.USED)),
                    Update.update("status", RightStatus.PENDING),
                    ReviewRight.class);
            throw e;
        }

        // 5. Événement review.created (Fidélité, Notification)
        eventPublisher.publishReviewCreated(saved);

        // 6. Mettre à jour le TrustScore ("met à jour") : publie trustscore.updated
        trustScoreService.recalculate(saved.getRevieweeId());

        return saved;
    }

    // READ
    public List<Review> getAll(int page, int size) {
        return reviewRepository.findAll(PageRequest.of(
                page, size, Sort.by(Sort.Direction.DESC, "createdAt"))).getContent();
    }

    public Review getById(String id) {
        return reviewRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Review introuvable : " + id));
    }

    public List<Review> getByReviewee(String revieweeId) {
        return reviewRepository.findByRevieweeId(revieweeId);
    }

    public List<Review> getByReviewer(String reviewerId) {
        return reviewRepository.findByReviewerId(reviewerId);
    }

    public List<Review> getByRide(String rideId) {
        return reviewRepository.findByRideId(rideId);
    }

    // UPDATE (seuls la note et le commentaire sont modifiables)
    public Review update(String id, Review updated) {
        Review existing = getById(id);
        existing.setRating(updated.getRating());
        existing.setComment(updated.getComment());
        Review saved = reviewRepository.save(existing);

        trustScoreService.recalculate(saved.getRevieweeId());
        return saved;
    }

    // DELETE
    public void delete(String id) {
        Review existing = getById(id);
        reviewRepository.deleteById(id);
        trustScoreService.recalculate(existing.getRevieweeId());
    }
}