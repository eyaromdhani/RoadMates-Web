package tn.esprit.autoloc.trajets.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.autoloc.trajets.entity.ProcessedEvent;
import tn.esprit.autoloc.trajets.entity.Ride;
import tn.esprit.autoloc.trajets.entity.RideStatus;
import tn.esprit.autoloc.trajets.messaging.InboundEvents;
import tn.esprit.autoloc.trajets.messaging.RabbitConfig;
import tn.esprit.autoloc.trajets.repository.ProcessedEventRepository;
import tn.esprit.autoloc.trajets.repository.RideRepository;

/**
 * ASYNCHRONE n°1 : gestion automatique des places.
 * booking.confirmed -> -seats ; booking.cancelled -> +seats ; OPEN <-> FULL selon les places restantes.
 * Idempotent : un même événement (eventId) n'est appliqué qu'une seule fois.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RideSeatsService {

    private final RideRepository rideRepo;
    private final ProcessedEventRepository processed;

    @Transactional
    public void apply(String routingKey, InboundEvents.Booking e) {
        String key = e.eventId() != null ? e.eventId() : routingKey + ":" + e.bookingId();
        if (processed.existsById(key)) {
            log.info("Événement {} déjà traité, ignoré", key);
            return;
        }
        processed.save(new ProcessedEvent(key, routingKey));

        Ride ride = e.rideId() == null ? null : rideRepo.findById(e.rideId()).orElse(null);
        if (ride == null) {
            log.warn("{} : trajet {} inconnu, événement ignoré", routingKey, e.rideId());
            return;
        }
        if (ride.getStatus() == RideStatus.CANCELLED || ride.getStatus() == RideStatus.COMPLETED) {
            log.info("{} : trajet {} déjà {}, places inchangées", routingKey, ride.getId(), ride.getStatus());
            return;
        }

        int seats = Math.max(1, e.seats());
        int total = ride.getSeatsTotal() == null ? 0 : ride.getSeatsTotal();
        int available = ride.getSeatsAvailable() == null ? total : ride.getSeatsAvailable();

        if (RabbitConfig.BOOKING_CONFIRMED.equals(routingKey)) {
            if (seats > available) {
                log.warn("Sur-réservation sur le trajet {} : {} places demandées, {} libres",
                        ride.getId(), seats, available);
            }
            available = Math.max(0, available - seats);
        } else if (RabbitConfig.BOOKING_CANCELLED.equals(routingKey)) {
            available = Math.min(total, available + seats);
        } else {
            log.warn("Clé de routage inattendue : {}", routingKey);
            return;
        }

        ride.setSeatsAvailable(available);
        if (ride.getStatus() == RideStatus.OPEN || ride.getStatus() == RideStatus.FULL) {
            ride.setStatus(available == 0 ? RideStatus.FULL : RideStatus.OPEN);
        }
        rideRepo.save(ride);
        log.info("Trajet {} : {} places libres, statut {}", ride.getId(), available, ride.getStatus());
    }
}
