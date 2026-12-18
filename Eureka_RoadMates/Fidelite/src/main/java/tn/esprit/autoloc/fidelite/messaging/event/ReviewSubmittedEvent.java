package tn.esprit.autoloc.fidelite.messaging.event;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Publie par MS5 (Avis) quand un avis est enregistre (cle review.created, champ "revieweeId"). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewSubmittedEvent(UUID eventId, String reviewId, String rideId,
                                   String reviewerId, @JsonAlias("revieweeId") String reviewedId, Integer rating) {
}
