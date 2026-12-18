package tn.esprit.autoloc.fidelite.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.config.FideliteRules;
import tn.esprit.autoloc.fidelite.dto.RideSettlementResult;
import tn.esprit.autoloc.fidelite.dto.RideSettlementResult.Entry;
import tn.esprit.autoloc.fidelite.entity.RideParticipant;
import tn.esprit.autoloc.fidelite.entity.Role;
import tn.esprit.autoloc.fidelite.entity.TransactionType;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.adapter.AvisAdapter;
import tn.esprit.autoloc.fidelite.integration.adapter.TrajetsAdapter;
import tn.esprit.autoloc.fidelite.integration.dto.RideDto;
import tn.esprit.autoloc.fidelite.repository.PointTransactionRepository;
import tn.esprit.autoloc.fidelite.repository.RideParticipantRepository;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reglement des points d'un trajet termine (appels synchrones OpenFeign) :
 * <ol>
 *   <li>MS1 Trajets : le trajet existe-t-il et est-il vraiment termine ? Qui est le conducteur ?</li>
 *   <li>Participants (alimentes en asynchrone par BookingConfirmed de MS2) : seuls eux sont credites.</li>
 *   <li>MS5 Avis : bonus de reputation (TrustScore) applique au total de chacun.</li>
 * </ol>
 * Idempotent : l'eventId est derive de (trajet, utilisateur), un second appel ne recredite personne.
 * Volontairement non transactionnel : aucun appel HTTP ne doit garder une transaction BD ouverte ;
 * chaque credit est atomique dans LoyaltyService.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RideSettlementService {
    private final TrajetsAdapter trajets;
    private final AvisAdapter avis;
    private final RideParticipantRepository participantRepository;
    private final RideParticipantService participantService;
    private final PointTransactionRepository transactionRepository;
    private final LoyaltyService loyaltyService;
    private final FideliteRules rules;

    public RideSettlementResult settle(String rideId) {
        // 1) MS1 fait foi sur l'etat du trajet
        RideDto ride = trajets.getRideOrFail(rideId);
        if (!rules.getRideCompletedStatus().equalsIgnoreCase(ride.status())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Le trajet " + rideId + " n'est pas termine (statut MS1 : " + ride.status() + ")");
        }

        // 2) participants connus via BookingConfirmed
        long passengers = participantRepository.findByRideId(rideId).stream()
                .filter(p -> p.getRole() == Role.PASSENGER).count();
        if (passengers == 0) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Aucun passager enregistre pour le trajet " + rideId + " (aucun BookingConfirmed recu).");
        }
        // le conducteur est celui declare par MS1, meme si l'evenement de reservation ne le contenait pas
        if (ride.driverId() != null) {
            participantService.register(rideId, ride.driverId(), Role.DRIVER);
        }

        List<Entry> entries = new ArrayList<>();
        int total = 0;
        for (RideParticipant p : participantRepository.findByRideId(rideId)) {
            Entry e = settleParticipant(ride, p, passengers);
            total += e.totalPoints();
            entries.add(e);
        }
        log.info("Trajet {} regle : {} points distribues a {} participant(s)", rideId, total, entries.size());
        return new RideSettlementResult(rideId, ride.status(), ride.route(), total, entries);
    }

    private Entry settleParticipant(RideDto ride, RideParticipant p, long passengers) {
        String rideId = p.getRideId();
        String userId = p.getUserId();

        if (p.getRole() == Role.DRIVER && ride.driverId() != null && !ride.driverId().equals(userId)) {
            return Entry.skipped(userId, p.getRole(),
                    "Conducteur incoherent avec MS1 (attendu : " + ride.driverId() + ")");
        }

        UUID eventId = settlementEventId(rideId, userId);
        if (transactionRepository.findByEventId(eventId).isPresent()) {
            return Entry.alreadySettled(userId, p.getRole());
        }

        int base = LoyaltyService.POINTS_RIDE_COMPLETED;
        int roleBonus = p.getRole() == Role.DRIVER
                ? (int) Math.min(passengers, rules.getDriverBonusMaxPassengers()) * rules.getDriverBonusPerPassenger()
                : 0;
        int trustBonus = percentOf(base + roleBonus, trustBonusPercent(userId));

        loyaltyService.earnPoints(userId, rideId, TransactionType.RIDE_COMPLETED, eventId,
                base + roleBonus + trustBonus);
        return Entry.awarded(userId, p.getRole(), base, roleBonus, trustBonus);
    }

    /** Bonus de reputation : paliers sur la note moyenne, a condition d'avoir assez d'avis. */
    int trustBonusPercent(String userId) {
        FideliteRules.Trust t = rules.getTrust();
        return avis.findTrustScore(userId)
                .filter(s -> s.averageRating() != null && s.reviewCount() != null)
                .filter(s -> s.reviewCount() >= t.getMinReviews())
                .map(s -> s.averageRating() >= t.getTier1Rating() ? t.getTier1BonusPercent()
                        : s.averageRating() >= t.getTier2Rating() ? t.getTier2BonusPercent() : 0)
                .orElse(0);
    }

    static int percentOf(int value, int percent) {
        return (value * percent + 50) / 100;   // arrondi a l'entier le plus proche
    }

    static UUID settlementEventId(String rideId, String userId) {
        return UUID.nameUUIDFromBytes(("RIDE_COMPLETED|" + rideId + "|" + userId).getBytes(StandardCharsets.UTF_8));
    }
}
