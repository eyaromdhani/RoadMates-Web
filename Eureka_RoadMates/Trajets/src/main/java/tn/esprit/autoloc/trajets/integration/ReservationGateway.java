package tn.esprit.autoloc.trajets.integration;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.trajets.client.ReservationClient;
import tn.esprit.autoloc.trajets.client.dto.BookingSummary;

import java.util.Optional;

/** Isole OpenFeign : traduit les pannes de Reservation en réponses claires pour Trajets. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationGateway{

    private final ReservationClient client;

    /** Obligatoire : si Reservation ne répond pas, on refuse l'action (503) plutôt que de risquer une incohérence. */
    public BookingSummary summary(Long rideId) {
        try {
            return client.summary(rideId);
        } catch (FeignException.NotFound e) {
            return BookingSummary.empty(rideId);      // trajet pas encore connu de Reservation : aucune réservation
        } catch (RuntimeException e) {
            log.error("Reservation indisponible pour le trajet {} : {}", rideId, e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Service Reservation indisponible : action impossible pour le moment");
        }
    }

    /** Facultatif : sert à enrichir un bilan, sans bloquer si Reservation est arrêté. */
    public Optional<BookingSummary> trySummary(Long rideId) {
        try {
            return Optional.of(client.summary(rideId));
        } catch (FeignException.NotFound e) {
            return Optional.of(BookingSummary.empty(rideId));
        } catch (RuntimeException e) {
            log.warn("Reservation indisponible (bilan partiel) pour le trajet {} : {}", rideId, e.getMessage());
            return Optional.empty();
        }
    }
}
