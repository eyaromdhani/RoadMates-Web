package tn.esprit.autoloc.trajets.service;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.trajets.client.dto.BookingSummary;
import tn.esprit.autoloc.trajets.client.dto.IncidentDto;
import tn.esprit.autoloc.trajets.config.RideProperties;
import tn.esprit.autoloc.trajets.entity.*;
import tn.esprit.autoloc.trajets.integration.IncidentGateway;
import tn.esprit.autoloc.trajets.integration.ReputationGateway;
import tn.esprit.autoloc.trajets.integration.ReservationGateway;
import tn.esprit.autoloc.trajets.messaging.EventPublisher;
import tn.esprit.autoloc.trajets.messaging.RabbitConfig;
import tn.esprit.autoloc.trajets.messaging.RideEvents;
import tn.esprit.autoloc.trajets.repository.RideRepository;
import tn.esprit.autoloc.trajets.dto.CancellationReport;
import tn.esprit.autoloc.trajets.dto.CompletionReport;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

import org.springframework.http.HttpStatus;

@Slf4j
@Service
@RequiredArgsConstructor
public class RideWorkflowService {
    private static final Set<String> SEVERE = Set.of("HIGH", "CRITICAL");
    private static final Set<String> CRITICAL = Set.of("CRITICAL");

    private final RideRepository rideRepo;
    private final VehicleService vehicleService;
    private final ReservationGateway reservations;
    private final ReputationGateway reputation;
    private final IncidentGateway incidents;
    private final EventPublisher events;
    private final RideProperties props;
    private final Clock clock;

    // ------------------------------------------------------------------ S3
    /** Publier un trajet contrôlé (véhicule, chevauchement, réputation Avis, incidents graves). */
    @Transactional
    public Ride publish(Ride in, UUID actorId) {
        UUID driverId = actorId != null ? actorId : in.getDriverId();
        if (driverId == null) {
            throw bad("Conducteur inconnu : en-tête X-User-Id ou driverId obligatoire");
        }
        if (actorId != null && in.getDriverId() != null && !actorId.equals(in.getDriverId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "driverId différent de l'utilisateur connecté");
        }

        // 1) validations locales
        validateRide(in.getFromCity(), in.getToCity(), in.getSeatsTotal(), in.getPricePerSeat());
        LocalDateTime now = now();
        if (in.getDepartureDatetime() == null
                || in.getDepartureDatetime().isBefore(now.plusMinutes(props.getMinLeadMinutes()))) {
            throw bad("Le départ doit être dans au moins " + props.getMinLeadMinutes() + " minutes");
        }
        if (in.getVehicle() == null || in.getVehicle().getId() == null) {
            throw bad("Un véhicule est obligatoire (vehicle.id)");
        }
        Vehicle vehicle = vehicleService.findById(in.getVehicle().getId());       // 404 si inconnu
        if (!driverId.equals(vehicle.getOwnerId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce véhicule n'appartient pas au conducteur");
        }
        checkVehicleCapacity(vehicle, in.getSeatsTotal());

        // 2) chevauchement avec un autre trajet du même conducteur
        LocalDateTime dep = in.getDepartureDatetime();
        List<Ride> clash = rideRepo.findByDriverIdAndStatusInAndDepartureDatetimeBetween(
                driverId, activeStatuses(), dep.minusHours(props.getOverlapHours()), dep.plusHours(props.getOverlapHours()));
        if (!clash.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le conducteur a déjà le trajet " + clash.get(0).getId() + " à moins de "
                            + props.getOverlapHours() + " h de ce départ");
        }

        // 3) + 4) synchrone -> Avis (réputation) et Incidents (incident grave non résolu).
        //    Les deux contrôles sont toujours exécutés : on cumule les motifs de refus.
        List<String> reasons = new ArrayList<>();

        reputation.trustScore(driverId.toString()).ifPresent(ts -> {
            if (ts.reviewCount() >= props.getMinReviews() && ts.averageRating() < props.getMinRating()) {
                reasons.add(String.format("note moyenne %.2f/5 sur %d avis (minimum %.1f)",
                        ts.averageRating(), ts.reviewCount(), props.getMinRating()));
            }
        });

        List<Long> previousRideIds = rideRepo.findByDriverId(driverId).stream().map(Ride::getId).toList();
        List<IncidentDto> severe = incidents.unresolvedOnTrips(previousRideIds, SEVERE);
        if (!severe.isEmpty()) {
            reasons.add("incident grave non résolu sur le trajet " + severe.get(0).tripId());
        }

        if (!reasons.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Publication refusée : " + String.join(" ; ", reasons));
        }

        // 5) création
        in.setId(null);
        in.setDriverId(driverId);
        in.setVehicle(vehicle);
        in.setStatus(RideStatus.OPEN);
        in.setSeatsAvailable(in.getSeatsTotal());
        linkChildren(in);
        Ride saved = rideRepo.save(in);

        events.publish(RabbitConfig.RIDE_PUBLISHED, new RideEvents.Published(
                UUID.randomUUID().toString(), saved.getId(), driverId.toString(), saved.getFromCity(),
                saved.getToCity(), saved.getDepartureDatetime(), saved.getSeatsTotal(),
                saved.getPricePerSeat(), now));
        return saved;
    }

    // ------------------------------------------------------------------ S1
    /** Modifier un trajet sans casser les réservations déjà confirmées. */
    @Transactional
    public Ride modify(Long id, Ride data, UUID actorId) {
        Ride r = find(id);
        requireDriver(r, actorId);
        LocalDateTime previousDeparture = r.getDepartureDatetime();   // pour l'événement ride.updated
        if (!r.getStatus().isBookable()) {
            throw conflict("Trajet non modifiable (statut " + r.getStatus() + ")");
        }

        BookingSummary summary = reservations.summary(id);          // synchrone -> Reservation
        int booked = summary.seatsBooked();
        Integer newSeats = data.getSeatsTotal() != null ? data.getSeatsTotal() : r.getSeatsTotal();
        if (newSeats == null || newSeats < 1) {
            throw bad("seatsTotal doit être supérieur ou égal à 1");
        }
        if (newSeats < booked) {
            throw conflict("Impossible de descendre à " + newSeats + " places : " + booked + " déjà réservées");
        }

        if (summary.confirmedBookings() > 0) {
            List<String> locked = new ArrayList<>();
            if (data.getFromCity() != null && !data.getFromCity().equalsIgnoreCase(r.getFromCity())) locked.add("fromCity");
            if (data.getToCity() != null && !data.getToCity().equalsIgnoreCase(r.getToCity())) locked.add("toCity");
            if (data.getDepartureDatetime() != null && !data.getDepartureDatetime().equals(r.getDepartureDatetime())) locked.add("departureDatetime");
            if (data.getPricePerSeat() != null && (r.getPricePerSeat() == null || data.getPricePerSeat().compareTo(r.getPricePerSeat()) != 0)) locked.add("pricePerSeat");
            if (!locked.isEmpty()) {
                throw conflict("Champs verrouillés : " + summary.confirmedBookings()
                        + " réservation(s) confirmée(s) → " + locked + ". Annulez le trajet pour les changer.");
            }
        }

        if (data.getFromCity() != null) r.setFromCity(data.getFromCity());
        if (data.getToCity() != null) r.setToCity(data.getToCity());
        if (data.getDepartureDatetime() != null) {
            if (data.getDepartureDatetime().isBefore(now())) {
                throw bad("La nouvelle date de départ est dans le passé");
            }
            r.setDepartureDatetime(data.getDepartureDatetime());
        }
        if (data.getPricePerSeat() != null) {
            if (data.getPricePerSeat().signum() <= 0) throw bad("pricePerSeat doit être positif");
            r.setPricePerSeat(data.getPricePerSeat());
        }
        if (data.getVehicle() != null && data.getVehicle().getId() != null) {
            Vehicle v = vehicleService.findById(data.getVehicle().getId());
            if (!r.getDriverId().equals(v.getOwnerId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce véhicule n'appartient pas au conducteur");
            }
            r.setVehicle(v);
        }
        if (r.getVehicle() != null) {
            checkVehicleCapacity(r.getVehicle(), newSeats);
        }
        validateRide(r.getFromCity(), r.getToCity(), newSeats, r.getPricePerSeat());

        r.setSeatsTotal(newSeats);
        r.setSeatsAvailable(newSeats - booked);
        r.setStatus(r.getSeatsAvailable() == 0 ? RideStatus.FULL : RideStatus.OPEN);

        if (data.getStops() != null) {
            r.getStops().clear();
            for (RideStop s : data.getStops()) {
                s.setId(null);
                s.setRide(r);
                r.getStops().add(s);
            }
        }
        if (data.getRecurrence() != null) {
            if (r.getRecurrence() == null) {
                RideRecurrence rec = data.getRecurrence();
                rec.setId(null);
                rec.setRide(r);
                r.setRecurrence(rec);
            } else {
                RideRecurrence rec = r.getRecurrence();
                rec.setDaysOfWeek(data.getRecurrence().getDaysOfWeek());
                rec.setStartDate(data.getRecurrence().getStartDate());
                rec.setEndDate(data.getRecurrence().getEndDate());
            }
        }
        Ride saved = rideRepo.save(r);
        // asynchrone -> Reservation (A2) : synchronise son index, reconfirmation si l'horaire change
        events.publish(RabbitConfig.RIDE_UPDATED, new RideEvents.Updated(
                UUID.randomUUID().toString(), RabbitConfig.RIDE_UPDATED, saved.getId(),
                saved.getDriverId().toString(), saved.getFromCity(), saved.getToCity(),
                saved.getDepartureDatetime(), previousDeparture,
                saved.getSeatsTotal(), saved.getPricePerSeat(), saved.getStatus().name(), now()));
        return saved;
    }

    // ------------------------------------------------------------------ S2 + asynchrone n°2
    /** Annuler un trajet : bilan des passagers touchés, pénalité selon le délai, puis événement ride.cancelled. */
    @Transactional
    public CancellationReport cancel(Long id, String reason, UUID actorId) {
        Ride r = find(id);
        requireDriver(r, actorId);
        if (!r.getStatus().isBookable()) {
            throw conflict("Annulation impossible (statut " + r.getStatus() + ")");
        }

        BookingSummary summary = reservations.summary(id);          // synchrone -> Reservation
        double hours = Duration.between(now(), r.getDepartureDatetime()).toMinutes() / 60.0;
        CancellationPolicy.Result policy = CancellationPolicy.evaluate(hours, summary.confirmedBookings());

        BigDecimal price = r.getPricePerSeat() == null ? BigDecimal.ZERO : r.getPricePerSeat();
        List<RideEvents.CancelledBooking> cancelled = summary.bookings().stream()
                .map(b -> new RideEvents.CancelledBooking(b.bookingId(), b.passengerId(), b.seats(),
                        price.multiply(BigDecimal.valueOf(b.seats()))))
                .toList();
        BigDecimal totalRefund = cancelled.stream().map(RideEvents.CancelledBooking::refundAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String why = (reason == null || reason.isBlank()) ? "Annulé par le conducteur" : reason.trim();
        r.setStatus(RideStatus.CANCELLED);
        r.setCancellationReason(why.length() > 200 ? why.substring(0, 200) : why);
        r.setCancelledAt(now());
        r.setPenaltyPoints(policy.penaltyPoints());
        rideRepo.save(r);

        events.publish(RabbitConfig.RIDE_CANCELLED, new RideEvents.Cancelled(
                UUID.randomUUID().toString(), r.getId(), r.getDriverId().toString(), r.getCancellationReason(),
                policy.policy(), policy.penaltyPoints(), cancelled, now()));

        String msg = policy.penaltyPoints() == 0
                ? "Annulation sans pénalité."
                : "Annulation tardive (" + policy.policy() + ") : pénalité de " + policy.penaltyPoints() + " points.";
        return new CancellationReport(r.getId(), policy.policy(), Math.round(hours * 10) / 10.0,
                summary.confirmedBookings(), totalRefund, policy.penaltyPoints(), msg, summary.bookings());
    }

    // ------------------------------------------------------------------ S4
    /** Démarrer un trajet : fenêtre horaire, au moins un passager confirmé, aucun incident critique ouvert. */
    @Transactional
    public Ride start(Long id, UUID actorId) {
        Ride r = find(id);
        requireDriver(r, actorId);
        if (!r.getStatus().isBookable()) {
            throw conflict("Démarrage impossible (statut " + r.getStatus() + ")");
        }
        if (now().isBefore(r.getDepartureDatetime().minusMinutes(props.getStartEarlyMinutes()))) {
            throw conflict("Trop tôt : le trajet peut démarrer " + props.getStartEarlyMinutes()
                    + " minutes avant l'heure de départ (" + r.getDepartureDatetime() + ")");
        }

        BookingSummary summary = reservations.summary(id);          // synchrone -> Reservation
        if (summary.confirmedBookings() < 1) {
            throw conflict("Démarrage impossible : aucun passager confirmé");
        }
        List<IncidentDto> critical = incidents.unresolvedOnTrips(List.of(id), CRITICAL);   // synchrone -> Incidents
        if (!critical.isEmpty()) {
            throw conflict("Démarrage bloqué : incident critique non résolu (" + critical.get(0).id() + ")");
        }

        r.setStatus(RideStatus.STARTED);
        return rideRepo.save(r);
    }

    /** Terminer un trajet : bilan de remplissage et de revenu, puis événement ride.completed. */
    @Transactional
    public CompletionReport complete(Long id, UUID actorId) {
        Ride r = find(id);
        requireDriver(r, actorId);
        if (r.getStatus() != RideStatus.STARTED) {
            throw conflict("Un trajet doit être démarré pour être terminé (statut " + r.getStatus() + ")");
        }

        Optional<BookingSummary> summary = reservations.trySummary(id);     // synchrone, non bloquant
        int total = r.getSeatsTotal() == null ? 0 : r.getSeatsTotal();
        int booked = summary.map(BookingSummary::seatsBooked)
                .orElse(total - (r.getSeatsAvailable() == null ? total : r.getSeatsAvailable()));
        List<String> passengers = summary.map(s -> s.bookings().stream()
                .map(BookingSummary.BookingLine::passengerId).distinct().toList()).orElse(List.of());

        BigDecimal price = r.getPricePerSeat() == null ? BigDecimal.ZERO : r.getPricePerSeat();
        BigDecimal revenue = price.multiply(BigDecimal.valueOf(booked));
        double occupancy = total == 0 ? 0 : BigDecimal.valueOf(booked * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();

        r.setStatus(RideStatus.COMPLETED);
        rideRepo.save(r);

        events.publish(RabbitConfig.RIDE_COMPLETED, new RideEvents.Completed(
                UUID.randomUUID().toString(), r.getId(), r.getDriverId().toString(), r.getFromCity(), r.getToCity(),
                booked, occupancy, revenue, passengers, now()));
        return new CompletionReport(r.getId(), booked, total, occupancy, revenue, passengers.size(), summary.isPresent());
    }

    // ------------------------------------------------------------------ helpers
    private Ride find(Long id) {
        return rideRepo.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ride not found: " + id));
    }

    private void requireDriver(Ride r, UUID actorId) {
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "En-tête X-User-Id manquant");
        }
        if (!actorId.equals(r.getDriverId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seul le conducteur de ce trajet peut faire cette action");
        }
    }

    private void validateRide(String from, String to, Integer seats, BigDecimal price) {
        if (from == null || from.isBlank() || to == null || to.isBlank()) {
            throw bad("Villes de départ et d'arrivée obligatoires");
        }
        if (from.trim().equalsIgnoreCase(to.trim())) {
            throw bad("Départ et arrivée identiques");
        }
        if (seats == null || seats < 1) {
            throw bad("seatsTotal doit être supérieur ou égal à 1");
        }
        if (price == null || price.signum() <= 0) {
            throw bad("pricePerSeat doit être positif");
        }
    }

    private void checkVehicleCapacity(Vehicle v, Integer seats) {
        if (v.getSeatsCount() != null && seats != null && seats > v.getSeatsCount()) {
            throw bad("Le véhicule n'a que " + v.getSeatsCount() + " places (demandé : " + seats + ")");
        }
    }

    private Set<RideStatus> activeStatuses() {
        EnumSet<RideStatus> s = EnumSet.noneOf(RideStatus.class);
        for (RideStatus st : RideStatus.values()) if (st.isActive()) s.add(st);
        return s;
    }

    private void linkChildren(Ride ride) {
        if (ride.getStops() == null) ride.setStops(new ArrayList<>());
        for (RideStop s : ride.getStops()) {
            s.setId(null);
            s.setRide(ride);
        }
        if (ride.getRecurrence() != null) {
            ride.getRecurrence().setId(null);
            ride.getRecurrence().setRide(ride);
        }
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static ResponseStatusException conflict(String m) { return new ResponseStatusException(HttpStatus.CONFLICT, m); }
}