package tn.esprit.autoloc.reservation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tn.esprit.autoloc.reservation.client.PaiementClient;
import tn.esprit.autoloc.reservation.client.dto.PaymentDto;
import tn.esprit.autoloc.reservation.client.dto.PaymentRequestDto;
import tn.esprit.autoloc.reservation.dto.BookingSummary;
import tn.esprit.autoloc.reservation.dto.CancellationResult;
import tn.esprit.autoloc.reservation.entity.*;
import tn.esprit.autoloc.reservation.messaging.BookingEventPublisher;
import tn.esprit.autoloc.reservation.messaging.RideEvent;
import tn.esprit.autoloc.reservation.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.reservation.client.TrajetsClient;
import tn.esprit.autoloc.reservation.client.dto.RideDto;
import java.time.Duration;
import java.time.LocalDateTime;

import tn.esprit.autoloc.reservation.client.AvisClient;
import tn.esprit.autoloc.reservation.client.dto.TrustScoreDto;
import tn.esprit.autoloc.reservation.dto.WaitlistPosition;

@Service
public class ReservationService {
    private final ReservationRepository repository;
    private final IndexTrajetRepository trajetRepository;
    private final HistoriqueStatutRepository historiqueRepository;

    private static final int HOLD_MINUTES = 15;
    private static final int MIN_HOURS_BEFORE_DEPARTURE = 2;
    private static final int MAX_SEATS_PER_BOOKING = 4;
    private static final Duration OVERLAP_WINDOW = Duration.ofHours(2);

    private final TrajetsClient trajetsClient;
    private static final int MAX_WAITLIST_SIZE = 10;
    private static final double MIN_TRUST_FOR_WAITLIST = 30.0;   // score sur 100
    private static final double DEFAULT_TRUST_SCORE = 50.0;
    private final AvisClient avisClient;
    private final PaiementClient paiementClient;
    private static final int MAX_LATE_CANCELLATIONS = 3;
    private static final int LATE_CANCELLATION_WINDOW_DAYS = 30;
    private final BookingEventPublisher eventPublisher;
    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);
    private static final long RECONFIRM_THRESHOLD_MINUTES = 60;   // décalage qui déclenche la reconfirmation
    private static final int RECONFIRM_DELAY_HOURS = 12;

    public ReservationService(ReservationRepository repository,
                              IndexTrajetRepository trajetRepository,
                              HistoriqueStatutRepository historiqueRepository, TrajetsClient trajetsClient, AvisClient avisClient, PaiementClient paiementClient, BookingEventPublisher eventPublisher) {
        this.repository = repository;
        this.trajetRepository = trajetRepository;
        this.historiqueRepository = historiqueRepository;
        this.trajetsClient = trajetsClient;
        this.avisClient = avisClient;
        this.paiementClient = paiementClient;
        this.eventPublisher = eventPublisher;
    }

    public List<Reservation> findAll() { return repository.findAll(); }

    public Reservation findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Réservation introuvable : " + id));
    }

    public List<Reservation> findByPassenger(Long passengerId) {
        return repository.findByPassengerId(passengerId);
    }

    public List<HistoriqueStatut> historique(Long id) {
        return historiqueRepository.findByBookingIdOrderByChangedAtAsc(id);
    }

    @Transactional
    public Reservation create(Long rideId, Long passengerId, int seats) {
        LocalDateTime now = LocalDateTime.now();

        // 1. Nombre de places demandé
        if (seats < 1 || seats > MAX_SEATS_PER_BOOKING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le nombre de places doit être entre 1 et " + MAX_SEATS_PER_BOOKING);
        }

        // 1 bis. Pénalité : trop d'annulations tardives récentes
        long lateCancellations = repository.countByPassengerIdAndLateCancellationTrueAndCancelledAtAfter(
                passengerId, now.minusDays(LATE_CANCELLATION_WINDOW_DAYS));
        if (lateCancellations >= MAX_LATE_CANCELLATIONS) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Réservation bloquée : " + lateCancellations + " annulations tardives en "
                            + LATE_CANCELLATION_WINDOW_DAYS + " jours");
        }

        // 2. Appel SYNCHRONE au ms Trajets : état réel du trajet
        RideDto ride = requireComplete(fetchRide(rideId));

        // 3. Le trajet doit être ouvert
        if (!"OPEN".equalsIgnoreCase(ride.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ce trajet n'est plus ouvert à la réservation (statut : " + ride.status() + ")");
        }

        // 4. Délai minimum avant le départ
        if (ride.departureDatetime() == null
                || ride.departureDatetime().isBefore(now.plusHours(MIN_HOURS_BEFORE_DEPARTURE))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Réservation impossible moins de " + MIN_HOURS_BEFORE_DEPARTURE + " h avant le départ");
        }

        // 5. Mise à jour de la copie locale du trajet
        IndexTrajet index = syncIndex(ride);

        // 6. Doublon et chevauchement avec les autres réservations du passager
        for (Reservation other : repository.findActiveByPassenger(
                passengerId, Status.CONFIRMEE, Status.EN_ATTENTE, now)) {

            if (other.getRide().getId().equals(index.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Vous avez déjà une réservation active sur ce trajet (#" + other.getId() + ")");
            }
            LocalDateTime otherDeparture = other.getRide().getDepartAt();
            if (otherDeparture != null
                    && Duration.between(otherDeparture, ride.departureDatetime()).abs()
                    .compareTo(OVERLAP_WINDOW) < 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ce trajet chevauche votre réservation #" + other.getId()
                                + " (départ " + otherDeparture + ")");
            }
        }

        // 7. Anti-surréservation : places réellement disponibles
        long occupied = repository.countOccupiedSeats(index.getId(), Status.CONFIRMEE, Status.EN_ATTENTE, now);
        long available = ride.seatsTotal() - occupied;
        if (seats > available) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Il ne reste que " + Math.max(available, 0) + " place(s) sur ce trajet");
        }

        // 8. Création de la réservation + blocage des places pendant 15 min
        Reservation r = new Reservation();
        r.setRide(index);
        r.setPassengerId(passengerId);
        r.setSeats(seats);
        r.setStatus(Status.EN_ATTENTE);
        r.setRequestedAt(now);
        r.setExpiresAt(now.plusMinutes(HOLD_MINUTES));
        r = repository.save(r);
        trace(r, null, Status.EN_ATTENTE);
        r.setUnitPrice(index.getPrice());

        // 9. Cache des places restantes (utilisé par la recherche)
        index.setSeatsLeft((int) (available - seats));
        trajetRepository.save(index);

        return r;
    }

    // Appel Feign + traduction des erreurs techniques en erreurs métier
    private RideDto fetchRide(Long rideId) {
        RideDto ride;
        try {
            ride = trajetsClient.getRide(rideId);
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trajet introuvable : " + rideId);
        } catch (FeignException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Trajets est indisponible, réessayez plus tard");
        }
        return ride;
    }

    // Trajet mal renseigné dans Trajets : on refuse proprement au lieu d'une NullPointerException
    private RideDto requireComplete(RideDto ride) {
        if (ride.seatsTotal() == null || ride.pricePerSeat() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Trajet #" + ride.id() + " incomplet (nombre de places ou prix manquant) : réservation impossible");
        }
        return ride;
    }

    // Crée ou met à jour la copie locale (IndexTrajet) à partir de la réponse de Trajets
    private IndexTrajet syncIndex(RideDto ride) {
        IndexTrajet index = trajetRepository.findByTrajetId(ride.id()).orElseGet(IndexTrajet::new);
        index.setTrajetId(ride.id());
        index.setDriverUuid(ride.driverId());
        index.setDeparture(ride.fromCity());
        index.setArrival(ride.toCity());
        index.setDepartAt(ride.departureDatetime());
        index.setPrice(ride.pricePerSeat() != null ? ride.pricePerSeat().doubleValue() : 0);
        index.setSeatsTotal(ride.seatsTotal());
        if (index.getId() == null) {
            index.setSeatsLeft(ride.seatsTotal());
        }
        return trajetRepository.save(index);
    }

    // ===================== S2 : LISTE D'ATTENTE =====================

    @Transactional
    public WaitlistPosition joinWaitlist(Long rideId, Long passengerId, int seats) {
        LocalDateTime now = LocalDateTime.now();

        // 1. Nombre de places
        if (seats < 1 || seats > MAX_SEATS_PER_BOOKING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Le nombre de places doit être entre 1 et " + MAX_SEATS_PER_BOOKING);
        }

        // 2. Le trajet doit être connu de Reservation (au moins une réservation passée par S1)
        IndexTrajet index = trajetRepository.findByTrajetId(rideId)
                .filter(t -> t.getSeatsTotal() != null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ce trajet n'est pas complet : réservez directement (POST /bookings)"));

        // 3. Liste fermée 2 h avant le départ
        if (index.getDepartAt() == null
                || index.getDepartAt().isBefore(now.plusHours(MIN_HOURS_BEFORE_DEPARTURE))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La liste d'attente est fermée moins de " + MIN_HOURS_BEFORE_DEPARTURE + " h avant le départ");
        }

        // 4. Le trajet doit être réellement complet pour cette demande
        long occupied = repository.countOccupiedSeats(index.getId(), Status.CONFIRMEE, Status.EN_ATTENTE, now);
        long available = index.getSeatsTotal() - occupied;
        if (seats <= available) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Il reste " + available + " place(s) : réservez directement (POST /bookings)");
        }

        // 5. Pas de doublon : déjà confirmé, déjà bloqué ou déjà inscrit sur ce trajet
        boolean already = repository.findByRideId(index.getId()).stream()
                .anyMatch(r -> r.getPassengerId().equals(passengerId)
                        && (r.getStatus() == Status.CONFIRMEE
                        || r.getStatus() == Status.LISTE_ATTENTE
                        || (r.getStatus() == Status.EN_ATTENTE
                        && r.getExpiresAt() != null && r.getExpiresAt().isAfter(now))));
        if (already) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Vous avez déjà une réservation ou une inscription en attente sur ce trajet");
        }

        // 6. Taille maximale de la file
        List<Reservation> queue = repository.findByRideIdAndStatusOrderByPriorityScoreDescRequestedAtAsc(
                index.getId(), Status.LISTE_ATTENTE);
        if (queue.size() >= MAX_WAITLIST_SIZE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La liste d'attente de ce trajet est complète (" + MAX_WAITLIST_SIZE + " inscrits)");
        }

        // 7. Appel SYNCHRONE au ms Avis : fiabilité du passager
        double trust = fetchTrustScore(passengerId);
        if (trust < MIN_TRUST_FOR_WAITLIST) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Score de confiance insuffisant (" + trust + "/100, minimum "
                            + MIN_TRUST_FOR_WAITLIST + ") pour s'inscrire en liste d'attente");
        }

        // 8. Inscription
        Reservation r = new Reservation();
        r.setRide(index);
        r.setPassengerId(passengerId);
        r.setSeats(seats);
        r.setStatus(Status.LISTE_ATTENTE);
        r.setRequestedAt(now);
        r.setPriorityScore(trust);
        r = repository.save(r);
        trace(r, null, Status.LISTE_ATTENTE);

        return waitlistPosition(r.getId());
    }

    @Transactional(readOnly = true)
    public WaitlistPosition waitlistPosition(Long reservationId) {
        Reservation r = findById(reservationId);
        if (r.getStatus() != Status.LISTE_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette réservation n'est pas en liste d'attente (statut : " + r.getStatus() + ")");
        }
        IndexTrajet ride = r.getRide();
        List<Reservation> queue = repository.findByRideIdAndStatusOrderByPriorityScoreDescRequestedAtAsc(
                ride.getId(), Status.LISTE_ATTENTE);

        int position = 0;
        int seatsAhead = 0;
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).getId().equals(r.getId())) {
                position = i + 1;
                break;
            }
            seatsAhead += queue.get(i).getSeats();
        }

        String chance;
        if (seatsAhead == 0) {
            chance = "ÉLEVÉE : vous serez le prochain servi si une place se libère";
        } else if (seatsAhead < ride.getSeatsTotal()) {
            chance = "MOYENNE : " + seatsAhead + " place(s) demandée(s) avant vous";
        } else {
            chance = "FAIBLE : la file devant vous dépasse la capacité du trajet";
        }

        return new WaitlistPosition(r.getId(), ride.getTrajetId(), position, queue.size(),
                r.getSeats(), seatsAhead, r.getPriorityScore(), chance);
    }

    @Transactional(readOnly = true)
    public List<Reservation> waitlistOfRide(Long rideId) {
        IndexTrajet index = trajetRepository.findByTrajetId(rideId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Aucune donnée pour le trajet " + rideId));
        return repository.findByRideIdAndStatusOrderByPriorityScoreDescRequestedAtAsc(
                index.getId(), Status.LISTE_ATTENTE);
    }

    // Appel Feign vers Avis + règles sur les cas particuliers
    private double fetchTrustScore(Long passengerId) {
        try {
            TrustScoreDto ts = avisClient.getTrustScore(String.valueOf(passengerId));
            // aucun avis reçu : on ne pénalise pas, score neutre
            return ts.reviewCount() == 0 ? DEFAULT_TRUST_SCORE : ts.score();
        } catch (FeignException.NotFound e) {
            return DEFAULT_TRUST_SCORE;     // nouvel utilisateur, jamais noté
        } catch (FeignException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Avis est indisponible, réessayez plus tard");
        }
    }

    // ===================== S3 : CONFIRMATION + PAIEMENT =====================

    @Transactional
    public Reservation confirm(Long reservationId) {
        LocalDateTime now = LocalDateTime.now();
        Reservation r = findById(reservationId);

        // 1. Seule une réservation en attente peut être confirmée
        if (r.getStatus() != Status.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une réservation EN_ATTENTE peut être confirmée (statut actuel : " + r.getStatus() + ")");
        }

        // 2. Le blocage de 15 min ne doit pas être expiré
        if (r.getExpiresAt() == null || r.getExpiresAt().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Le délai de paiement de " + HOLD_MINUTES + " min est dépassé : refaites une réservation");
        }
        if (r.getRide().getTrajetId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Réservation ancienne non liée au service Trajets");
        }

        // 3. Appel SYNCHRONE n°1 : Trajets, le trajet est-il toujours valide ?
        RideDto ride = requireComplete(fetchRide(r.getRide().getTrajetId()));
        if (!"OPEN".equalsIgnoreCase(ride.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le trajet n'est plus ouvert (statut : " + ride.status() + ") : confirmation impossible");
        }
        if (ride.departureDatetime() == null || ride.departureDatetime().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le trajet est déjà parti");
        }

        // 4. Prix garanti : le passager paie le prix le plus bas entre celui réservé et le prix actuel
        double currentPrice = ride.pricePerSeat() != null ? ride.pricePerSeat().doubleValue() : 0;
        double bookedPrice = r.getUnitPrice() != null ? r.getUnitPrice() : currentPrice;
        double unitPrice = Math.min(bookedPrice, currentPrice);
        BigDecimal amount = BigDecimal.valueOf(unitPrice * r.getSeats()).setScale(2, RoundingMode.HALF_UP);

        // 5. Appel SYNCHRONE n°2 : Paiement, débit du portefeuille du passager
        PaymentDto payment = pay(r, ride, amount);

        // 6. Confirmation locale, avec compensation si l'enregistrement échoue
        try {
            Status old = r.getStatus();
            r.setStatus(Status.CONFIRMEE);
            r.setUnitPrice(unitPrice);
            r.setAmountPaid(amount.doubleValue());
            r.setPaymentId(payment.id());
            r = repository.saveAndFlush(r);
            trace(r, old, Status.CONFIRMEE);
            eventPublisher.publish("booking.confirmed", r, "Paiement accepté : " + amount + " DT");
            return r;
        } catch (RuntimeException e) {
            refundQuietly(r.getPassengerId(), payment.id());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Erreur lors de la confirmation : le paiement a été automatiquement remboursé");
        }
    }

    // Appel Feign vers Paiement + traduction des erreurs en messages métier
    private PaymentDto pay(Reservation r, RideDto ride, BigDecimal amount) {
        String payerId = String.valueOf(r.getPassengerId());
        String description = "Reservation #" + r.getId() + " : " + ride.fromCity() + " -> " + ride.toCity()
                + " (" + r.getSeats() + " place(s))";
        try {
            return paiementClient.pay(payerId,
                    new PaymentRequestDto(String.valueOf(ride.driverId()), amount, description));
        } catch (FeignException e) {
            if (e.status() == 402) {
                throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                        "Solde insuffisant : " + amount + " DT nécessaires. Rechargez votre portefeuille avant "
                                + r.getExpiresAt().toLocalTime().withNano(0));
            }
            if (e.status() == 404) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Le passager " + payerId + " n'a pas de portefeuille : créez-le avant de confirmer");
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Paiement est indisponible : réservation non confirmée, rien n'a été débité");
        }
    }

    // Remboursement de compensation (ne doit jamais faire échouer la réponse)
    private void refundQuietly(Long passengerId, UUID paymentId) {
        try {
            paiementClient.refund(String.valueOf(passengerId), paymentId);
        } catch (Exception ignored) {
            // à tracer dans les logs en production
        }
    }
    // ===================== S4 : ANNULATION + REMBOURSEMENT =====================

    @Transactional
    public CancellationResult cancel(Long reservationId) {
        LocalDateTime now = LocalDateTime.now();
        Reservation r = findById(reservationId);
        Status old = r.getStatus();

        // 1. Statuts annulables
        if (old != Status.EN_ATTENTE && old != Status.CONFIRMEE && old != Status.LISTE_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cette réservation ne peut pas être annulée (statut : " + old + ")");
        }

        // 2. Liste d'attente : simple retrait, aucun argent en jeu
        if (old == Status.LISTE_ATTENTE) {
            markCancelled(r, old, now, 0.0, false);
            return new CancellationResult(r.getId(), "RETRAIT_LISTE_ATTENTE", 0, 0, 0, 0, List.of(),
                    "Vous avez quitté la liste d'attente");
        }
        if (r.getRide().getTrajetId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Réservation ancienne non liée au service Trajets");
        }

        // 3. Appel SYNCHRONE n°1 : Trajets (heure de départ + statut)
        RideDto ride = fetchRide(r.getRide().getTrajetId());
        boolean driverCancelled = "CANCELLED".equalsIgnoreCase(ride.status());
        if (!driverCancelled && ride.departureDatetime().isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Le trajet est déjà parti : annulation impossible");
        }

        boolean scheduleChanged = Boolean.TRUE.equals(r.getReconfirmationRequired());

        // 4. Politique de remboursement
        long hoursLeft = Duration.between(now, ride.departureDatetime()).toHours();
        int percent;
        String policy;
        if (driverCancelled)      { percent = 100; policy = "TRAJET_ANNULE_PAR_LE_CONDUCTEUR"; }
        else if (scheduleChanged) { percent = 100; policy = "CHANGEMENT_HORAIRE_PAR_LE_CONDUCTEUR"; }
        else if (hoursLeft >= 24) { percent = 100; policy = "PLUS_DE_24H_AVANT_DEPART"; }
        else if (hoursLeft >= MIN_HOURS_BEFORE_DEPARTURE) { percent = 50; policy = "ENTRE_2H_ET_24H_AVANT_DEPART"; }
        else                      { percent = 0;   policy = "MOINS_DE_2H_AVANT_DEPART"; }

        double paid = r.getAmountPaid() != null ? r.getAmountPaid() : 0;
        double refunded = 0;
        double fee = 0;

        // 5. Appel SYNCHRONE n°2 : Paiement (seulement si la réservation a été payée)
        if (old == Status.CONFIRMEE && r.getPaymentId() != null && percent > 0) {
            refundPayment(r);                     // remboursement total
            refunded = paid;
            if (percent < 100) {                  // le conducteur garde sa part
                fee = round2(paid * (100 - percent) / 100.0);
                if (chargeCancellationFee(r, ride, fee)) {
                    refunded = round2(paid - fee);
                } else {
                    fee = 0;                      // frais non prélevés : le passager garde tout
                }
            }
        } else if (old == Status.CONFIRMEE) {
            fee = paid;                           // 0 % : le conducteur garde tout
        }

        // 6. Annulation locale
        boolean late = old == Status.CONFIRMEE && !driverCancelled && percent < 100;
        markCancelled(r, old, now, refunded, late);
        eventPublisher.publish("booking.cancelled", r,
                "Annulée par le passager : remboursement " + refunded + " DT (" + percent + " %)");

        // 7. Places libérées -> promotion de la liste d'attente (sauf si le trajet lui-même est annulé)
        List<Long> promoted = driverCancelled ? List.of() : promoteWaitlist(r.getRide(), now);

        String message = "Réservation annulée. Remboursement : " + refunded + " DT (" + percent + " %)."
                + (promoted.isEmpty() ? "" : " " + promoted.size() + " passager(s) promu(s) depuis la liste d'attente.")
                + (late ? " Attention : annulation tardive comptabilisée." : "");

        return new CancellationResult(r.getId(), policy, percent, paid, refunded, fee, promoted, message);
    }

    private void markCancelled(Reservation r, Status old, LocalDateTime now, double refunded, boolean late) {
        r.setStatus(Status.ANNULEE);
        r.setCancelledAt(now);
        r.setAmountRefunded(refunded);
        r.setLateCancellation(late);
        r.setExpiresAt(null);
        repository.saveAndFlush(r);
        trace(r, old, Status.ANNULEE);
    }

    // Les premiers de la file dont la demande tient dans les places libres passent EN_ATTENTE (15 min pour payer)
    private List<Long> promoteWaitlist(IndexTrajet ride, LocalDateTime now) {
        List<Long> promoted = new ArrayList<>();
        if (ride.getSeatsTotal() == null) return promoted;

        long free = ride.getSeatsTotal()
                - repository.countOccupiedSeats(ride.getId(), Status.CONFIRMEE, Status.EN_ATTENTE, now);

        for (Reservation w : repository.findByRideIdAndStatusOrderByPriorityScoreDescRequestedAtAsc(
                ride.getId(), Status.LISTE_ATTENTE)) {
            if (free <= 0) break;
            if (w.getSeats() <= free) {
                w.setStatus(Status.EN_ATTENTE);
                w.setExpiresAt(now.plusMinutes(HOLD_MINUTES));
                w.setUnitPrice(ride.getPrice());
                repository.save(w);
                trace(w, Status.LISTE_ATTENTE, Status.EN_ATTENTE);
                free -= w.getSeats();
                promoted.add(w.getId());
                eventPublisher.publish("booking.promoted", w,
                        "Une place s'est libérée : vous avez " + HOLD_MINUTES + " min pour payer");
            }
        }
        ride.setSeatsLeft((int) Math.max(free, 0));
        trajetRepository.save(ride);
        return promoted;
    }

    private void refundPayment(Reservation r) {
        try {
            paiementClient.refund(String.valueOf(r.getPassengerId()), r.getPaymentId());
        } catch (FeignException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Paiement est indisponible : la réservation n'a pas été annulée");
        }
    }

    // Frais d'annulation : nouveau paiement du passager vers le conducteur
    private boolean chargeCancellationFee(Reservation r, RideDto ride, double fee) {
        try {
            paiementClient.pay(String.valueOf(r.getPassengerId()), new PaymentRequestDto(
                    String.valueOf(ride.driverId()),
                    BigDecimal.valueOf(fee).setScale(2, RoundingMode.HALF_UP),
                    "Frais d'annulation reservation #" + r.getId()));
            return true;
        } catch (FeignException e) {
            return false;
        }
    }

    private double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    // ===================== PAIEMENT À L'INITIATIVE DU MS PAIEMENT =====================

    // Paiement a déjà bloqué les fonds (escrow) : on confirme sans débiter une seconde fois
    @Transactional
    public Reservation confirmPaid(Long reservationId, UUID paymentId, BigDecimal amount) {
        Reservation r = findById(reservationId);
        if (r.getStatus() != Status.EN_ATTENTE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une réservation EN_ATTENTE peut être confirmée (statut actuel : " + r.getStatus() + ")");
        }
        if (r.getExpiresAt() == null || r.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "Le délai de paiement de " + HOLD_MINUTES + " min est dépassé : refaites une réservation");
        }
        r.setStatus(Status.CONFIRMEE);
        r.setPaymentId(paymentId);
        r.setAmountPaid(amount.doubleValue());
        r = repository.saveAndFlush(r);
        trace(r, Status.EN_ATTENTE, Status.CONFIRMEE);
        eventPublisher.publish("booking.confirmed", r, "Paiement accepté : " + amount + " DT");
        return r;
    }

    // Paiement a déjà remboursé selon sa politique : on annule sans rembourser une seconde fois
    @Transactional
    public Reservation cancelRefunded(Long reservationId, BigDecimal refunded) {
        LocalDateTime now = LocalDateTime.now();
        Reservation r = findById(reservationId);
        if (r.getStatus() != Status.CONFIRMEE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Seule une réservation CONFIRMEE peut être remboursée (statut actuel : " + r.getStatus() + ")");
        }
        double paid = r.getAmountPaid() != null ? r.getAmountPaid() : 0;
        markCancelled(r, Status.CONFIRMEE, now, refunded.doubleValue(), refunded.doubleValue() < paid);
        eventPublisher.publish("booking.cancelled", r,
                "Annulée par le passager : remboursement " + refunded + " DT");
        promoteWaitlist(r.getRide(), now);
        return r;
    }

    // ===================== A1 : EXPIRATION AUTOMATIQUE =====================

    @Transactional
    public int expireOverdueHolds() {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> overdue = repository.findByStatusAndExpiresAtBefore(Status.EN_ATTENTE, now);
        if (overdue.isEmpty()) return 0;

        // trajets touchés (pour promouvoir leur liste d'attente ensuite)
        Map<Long, IndexTrajet> rides = new LinkedHashMap<>();

        for (Reservation r : overdue) {
            r.setStatus(Status.EXPIREE);
            repository.save(r);
            trace(r, Status.EN_ATTENTE, Status.EXPIREE);
            eventPublisher.publish("booking.expired", r,
                    "Délai de paiement de " + HOLD_MINUTES + " min dépassé : places libérées");
            rides.put(r.getRide().getId(), r.getRide());
        }
        repository.flush();

        // les places libérées profitent à la liste d'attente
        for (IndexTrajet ride : rides.values()) {
            promoteWaitlist(ride, now);
        }
        return overdue.size();
    }

    // ===================== A2 : ÉVÉNEMENTS DE TRAJETS =====================

    // Le conducteur annule : annulation en cascade + remboursement intégral
    @Transactional
    public void onRideCancelled(RideEvent e) {
        IndexTrajet index = trajetRepository.findByTrajetId(e.rideId()).orElse(null);
        if (index == null) {
            return;                                   // aucune réservation sur ce trajet
        }
        index.setStatus("CANCELLED");
        index.setSeatsLeft(0);
        trajetRepository.save(index);

        LocalDateTime now = LocalDateTime.now();
        int count = 0;
        for (Reservation r : repository.findByRideId(index.getId())) {
            Status old = r.getStatus();
            // idempotence : les réservations déjà annulées / expirées / terminées sont ignorées
            if (old != Status.EN_ATTENTE && old != Status.CONFIRMEE && old != Status.LISTE_ATTENTE) {
                continue;
            }
            double refunded = 0;
            if (old == Status.CONFIRMEE && r.getPaymentId() != null) {
                refundPayment(r);                     // échec -> exception -> 3 essais puis DLQ
                refunded = r.getAmountPaid() != null ? r.getAmountPaid() : 0;
            }
            markCancelled(r, old, now, refunded, false);
            eventPublisher.publish("booking.cancelled", r,
                    "Trajet annulé par le conducteur : remboursement intégral de " + refunded + " DT");
            count++;
        }
        log.info("A2 : trajet #{} annulé -> {} réservation(s) annulée(s)", e.rideId(), count);
    }

    // A3 : fin de trajet (ride.completed publié par Trajets) -> clôture de toutes les réservations
    @Transactional
    public void onRideCompleted(RideEvent e) {
        IndexTrajet index = trajetRepository.findByTrajetId(e.rideId()).orElse(null);
        if (index == null) {
            return;                                   // aucune réservation sur ce trajet
        }
        index.setStatus("COMPLETED");
        index.setSeatsLeft(0);
        trajetRepository.save(index);

        int completed = 0, expired = 0, waitlistClosed = 0;
        for (Reservation r : repository.findByRideId(index.getId())) {
            Status old = r.getStatus();
            switch (old) {
                case CONFIRMEE -> {                   // passager payé et transporté
                    r.setStatus(Status.TERMINEE);
                    repository.save(r);
                    trace(r, old, Status.TERMINEE);
                    eventPublisher.publish("booking.completed", r,
                            "Trajet effectué : vous pouvez maintenant noter le conducteur");
                    completed++;
                }
                case EN_ATTENTE -> {                  // jamais confirmée : place libérée sans frais
                    r.setStatus(Status.EXPIREE);
                    repository.save(r);
                    trace(r, old, Status.EXPIREE);
                    eventPublisher.publish("booking.expired", r,
                            "Le trajet a eu lieu sans votre confirmation : réservation expirée, aucun frais");
                    expired++;
                }
                case LISTE_ATTENTE -> {               // le trajet est passé : la liste d'attente est close
                    r.setStatus(Status.EXPIREE);
                    repository.save(r);
                    trace(r, old, Status.EXPIREE);
                    eventPublisher.publish("booking.waitlist-closed", r,
                            "Le trajet a eu lieu : la liste d'attente est clôturée");
                    waitlistClosed++;
                }
                default -> { }                        // idempotence : déjà terminée / annulée / expirée
            }
        }
        log.info("A3 : trajet #{} terminé -> {} terminée(s), {} expirée(s), {} liste(s) d'attente clôturée(s)",
                e.rideId(), completed, expired, waitlistClosed);
    }

    // Le conducteur modifie : synchronisation + reconfirmation si l'horaire bouge de plus d'1 h
    @Transactional
    public void onRideUpdated(RideEvent e) {
        IndexTrajet index = trajetRepository.findByTrajetId(e.rideId()).orElse(null);
        if (index == null) {
            return;
        }
        LocalDateTime oldDeparture = index.getDepartAt();

        // synchronisation de la copie locale (CQRS)
        index.setDriverUuid(e.driverId());
        index.setDeparture(e.fromCity());
        index.setArrival(e.toCity());
        index.setDepartAt(e.departureDatetime());
        index.setPrice(e.pricePerSeat() != null ? e.pricePerSeat().doubleValue() : index.getPrice());
        index.setSeatsTotal(e.seatsTotal());
        index.setStatus(e.status());
        trajetRepository.save(index);

        if (oldDeparture == null || e.departureDatetime() == null) {
            return;
        }
        long shift = Duration.between(oldDeparture, e.departureDatetime()).abs().toMinutes();
        if (shift < RECONFIRM_THRESHOLD_MINUTES) {
            return;                                   // petit changement : rien à faire
        }

        LocalDateTime now = LocalDateTime.now();
        int count = 0;
        for (Reservation r : repository.findByRideId(index.getId())) {
            if (r.getStatus() == Status.CONFIRMEE && !Boolean.TRUE.equals(r.getReconfirmationRequired())) {
                r.setReconfirmationRequired(true);
                r.setReconfirmDeadline(now.plusHours(RECONFIRM_DELAY_HOURS));
                repository.save(r);
                eventPublisher.publish("booking.reconfirmation-required", r,
                        "Départ déplacé de " + oldDeparture + " à " + e.departureDatetime()
                                + " : reconfirmez ou annulez sans frais avant " + r.getReconfirmDeadline().withNano(0));
                count++;
            }
        }
        log.info("A2 : trajet #{} décalé de {} min -> {} passager(s) doivent reconfirmer", e.rideId(), shift, count);
    }

    // Le passager accepte le nouvel horaire
    @Transactional
    public Reservation reconfirm(Long reservationId) {
        Reservation r = findById(reservationId);
        if (!Boolean.TRUE.equals(r.getReconfirmationRequired())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Aucune reconfirmation n'est demandée pour cette réservation");
        }
        if (r.getReconfirmDeadline() != null && r.getReconfirmDeadline().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Le délai de reconfirmation est dépassé");
        }
        r.setReconfirmationRequired(false);
        r.setReconfirmDeadline(null);
        r = repository.save(r);
        eventPublisher.publish("booking.reconfirmed", r, "Le passager accepte le nouvel horaire");
        return r;
    }

    @Transactional
    public Reservation changeStatus(Long id, Status newStatus) {
        Reservation r = findById(id);
        Status old = r.getStatus();
        if (old == newStatus) return r;

        if (newStatus == Status.CONFIRMEE || newStatus == Status.ANNULEE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Utilisez POST /bookings/" + id + (newStatus == Status.CONFIRMEE ? "/confirm" : "/cancel"));
        }

        r.setStatus(newStatus);
        r = repository.save(r);
        trace(r, old, newStatus);
        return r;
    }

    @Transactional
    public void delete(Long id) {
        Reservation r = findById(id);
        if (r.getStatus() != Status.ANNULEE) {
            IndexTrajet ride = r.getRide();
            ride.setSeatsLeft(ride.getSeatsLeft() + r.getSeats());
            trajetRepository.save(ride);
        }
        repository.delete(r);   // l'historique est supprimé en cascade
    }

    private void trace(Reservation r, Status oldS, Status newS) {
        HistoriqueStatut h = new HistoriqueStatut();
        h.setBooking(r);
        h.setOldStatus(oldS);
        h.setNewStatus(newS);
        historiqueRepository.save(h);
    }

    // Bilan d'un trajet pour Trajets (modifier / annuler / démarrer / terminer)
    @Transactional(readOnly = true)
    public BookingSummary summary(Long trajetId) {
        List<Reservation> all = repository.findByRide_TrajetId(trajetId);
        List<Reservation> confirmed = all.stream()
                .filter(r -> r.getStatus() == Status.CONFIRMEE)
                .toList();
        // places occupées = confirmées + bloquées (même règle que l'anti-surréservation S1)
        int seatsBooked = all.stream()
                .filter(r -> r.getStatus() == Status.CONFIRMEE || r.getStatus() == Status.EN_ATTENTE)
                .mapToInt(Reservation::getSeats)
                .sum();
        List<BookingSummary.BookingLine> lines = confirmed.stream()
                .map(r -> new BookingSummary.BookingLine(r.getId(), String.valueOf(r.getPassengerId()),
                        r.getSeats(), r.getStatus().name()))
                .toList();
        return new BookingSummary(trajetId, confirmed.size(), seatsBooked, lines);
    }
}
