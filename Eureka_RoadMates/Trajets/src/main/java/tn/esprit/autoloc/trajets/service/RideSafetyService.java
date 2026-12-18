package tn.esprit.autoloc.trajets.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.autoloc.trajets.entity.ProcessedEvent;
import tn.esprit.autoloc.trajets.entity.Ride;
import tn.esprit.autoloc.trajets.entity.RideStatus;
import tn.esprit.autoloc.trajets.integration.IncidentGateway;
import tn.esprit.autoloc.trajets.messaging.EventPublisher;
import tn.esprit.autoloc.trajets.messaging.InboundEvents;
import tn.esprit.autoloc.trajets.messaging.RabbitConfig;
import tn.esprit.autoloc.trajets.messaging.RideEvents;
import tn.esprit.autoloc.trajets.repository.ProcessedEventRepository;
import tn.esprit.autoloc.trajets.repository.RideRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * ASYNCHRONE n°3 : sécurité d'un trajet.
 * incident.reported (gravité CRITICAL) -> trajet SUSPENDED + publication de ride.suspended.
 * incident.resolved (CRITICAL)         -> reprise du trajet s'il ne reste aucun incident critique non résolu
 *                                        (vérification synchrone auprès d'Incidents).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RideSafetyService {

    private static final Set<String> CRITICAL = Set.of("CRITICAL");

    private final RideRepository rideRepo;
    private final ProcessedEventRepository processed;
    private final IncidentGateway incidents;
    private final EventPublisher events;

    @Transactional
    public void apply(String routingKey, InboundEvents.Incident e) {
        String key = e.eventId() != null ? e.eventId() : routingKey + ":" + e.incidentId();
        if (processed.existsById(key)) {
            log.info("Événement {} déjà traité, ignoré", key);
            return;
        }
        processed.save(new ProcessedEvent(key, routingKey));

        if (e.tripId() == null || !CRITICAL.contains(String.valueOf(e.severity()))) {
            log.info("{} : gravité {} ou trajet absent, aucune action", routingKey, e.severity());
            return;
        }
        Ride ride = rideRepo.findById(e.tripId()).orElse(null);
        if (ride == null) {
            log.warn("{} : trajet {} inconnu, ignoré", routingKey, e.tripId());
            return;
        }

        if (RabbitConfig.INCIDENT_REPORTED.equals(routingKey)) {
            suspend(ride, e);
        } else if (RabbitConfig.INCIDENT_RESOLVED.equals(routingKey)) {
            resume(ride);
        }
    }

    private void suspend(Ride ride, InboundEvents.Incident e) {
        RideStatus st = ride.getStatus();
        if (st != RideStatus.OPEN && st != RideStatus.FULL && st != RideStatus.STARTED) {
            log.info("Trajet {} en statut {} : suspension inutile", ride.getId(), st);
            return;
        }
        ride.setStatusBeforeSuspension(st);
        ride.setStatus(RideStatus.SUSPENDED);
        rideRepo.save(ride);
        events.publish(RabbitConfig.RIDE_SUSPENDED, new RideEvents.Suspended(
                UUID.randomUUID().toString(), ride.getId(), String.valueOf(ride.getDriverId()),
                e.incidentId(), e.severity(), st.name(), LocalDateTime.now()));
        log.warn("Trajet {} SUSPENDU (incident critique {})", ride.getId(), e.incidentId());
    }

    private void resume(Ride ride) {
        if (ride.getStatus() != RideStatus.SUSPENDED) {
            return;
        }
        List<?> remaining = incidents.unresolvedOnTrips(List.of(ride.getId()), CRITICAL);
        if (!remaining.isEmpty()) {
            log.info("Trajet {} : {} incident(s) critique(s) encore ouvert(s), reste suspendu",
                    ride.getId(), remaining.size());
            return;
        }
        RideStatus back = ride.getStatusBeforeSuspension();
        if (back == null) {
            int avail = ride.getSeatsAvailable() == null ? 1 : ride.getSeatsAvailable();
            back = avail == 0 ? RideStatus.FULL : RideStatus.OPEN;
        }
        ride.setStatus(back);
        ride.setStatusBeforeSuspension(null);
        rideRepo.save(ride);
        events.publish(RabbitConfig.RIDE_RESUMED, new RideEvents.Resumed(
                UUID.randomUUID().toString(), ride.getId(), String.valueOf(ride.getDriverId()), LocalDateTime.now()));
        log.info("Trajet {} repris (statut {})", ride.getId(), back);
    }
}
