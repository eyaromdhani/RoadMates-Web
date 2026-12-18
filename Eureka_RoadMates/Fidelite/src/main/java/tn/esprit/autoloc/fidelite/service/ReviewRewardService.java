package tn.esprit.autoloc.fidelite.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.entity.TransactionType;
import tn.esprit.autoloc.fidelite.messaging.event.ReviewSubmittedEvent;
import tn.esprit.autoloc.fidelite.repository.RideParticipantRepository;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewRewardService {
    private final RideParticipantRepository participantRepository;
    private final LoyaltyService loyaltyService;

    /**
     * Recompense un avis (+5 pts) uniquement si son auteur a reellement participe au trajet :
     * evite de farmer des points avec des avis sur des trajets non effectues.
     */
    public void reward(ReviewSubmittedEvent event) {
        if (event.rideId() == null || event.reviewerId() == null) {
            throw new IllegalArgumentException("ReviewSubmitted invalide (rideId/reviewerId manquant) : " + event);
        }
        if (!participantRepository.existsByRideIdAndUserId(event.rideId(), event.reviewerId())) {
            log.warn("Avis {} ignore : {} n'est pas participant du trajet {}",
                    event.reviewId(), event.reviewerId(), event.rideId());
            return;
        }
        UUID eventId = event.eventId() != null ? event.eventId()
                : UUID.nameUUIDFromBytes(("REVIEW|" + event.reviewId()).getBytes(StandardCharsets.UTF_8));
        loyaltyService.earn(event.reviewerId(), event.rideId(), TransactionType.REVIEW_SUBMITTED, eventId);
    }
}
