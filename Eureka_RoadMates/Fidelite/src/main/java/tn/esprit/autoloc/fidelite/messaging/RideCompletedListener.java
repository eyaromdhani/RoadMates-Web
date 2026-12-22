package tn.esprit.autoloc.fidelite.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.entity.Role;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.messaging.event.RideCompletedEvent;
import tn.esprit.autoloc.fidelite.service.RideParticipantService;
import tn.esprit.autoloc.fidelite.service.RideSettlementService;

/**
 * MS1 -> Fidelite : a la fin d'un trajet, les points sont attribues automatiquement
 * (meme logique, et meme idempotence, que POST /api/loyalty/rides/{id}/settle).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RideCompletedListener {
    private final RideParticipantService participants;
    private final RideSettlementService settlement;

    @RabbitListener(queues = RabbitConfig.RIDE_COMPLETED_QUEUE)
    public void onRideCompleted(RideCompletedEvent event) {
        if (event.rideId() == null) {
            throw new IllegalArgumentException("RideCompleted invalide (rideId manquant) : " + event);
        }
        // Trajets connait la liste finale des passagers : on complete ce que BookingConfirmed aurait pu manquer
        if (event.passengerIds() != null) {
            event.passengerIds().stream()
                    .filter(id -> id != null && !id.isBlank())
                    .forEach(id -> participants.register(event.rideId(), id, Role.PASSENGER));
        }
        if (event.driverId() != null && !event.driverId().isBlank()) {
            participants.register(event.rideId(), event.driverId(), Role.DRIVER);
        }
        try {
            settlement.settle(event.rideId());
        } catch (BusinessException e) {
            if (e.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
                throw e;   // Trajets ou Avis momentanement indisponible : retry puis DLQ
            }
            // 404 / 409 (aucun passager, statut inattendu...) : rejouer ne changerait rien
            log.warn("Reglement automatique du trajet {} ignore : {}", event.rideId(), e.getMessage());
        }
    }
}