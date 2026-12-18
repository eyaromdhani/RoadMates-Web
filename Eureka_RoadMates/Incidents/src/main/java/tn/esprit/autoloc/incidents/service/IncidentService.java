package tn.esprit.autoloc.incidents.service;

import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.incidents.client.AvisClient;
import tn.esprit.autoloc.incidents.client.BookingClient;
import tn.esprit.autoloc.incidents.client.RideClient;
import tn.esprit.autoloc.incidents.dto.BookingResponse;
import tn.esprit.autoloc.incidents.dto.IncidentCredibilityResponse;
import tn.esprit.autoloc.incidents.dto.IncidentImpactResponse;
import tn.esprit.autoloc.incidents.dto.IncidentPriorityResponse;
import tn.esprit.autoloc.incidents.dto.ReportIncidentRequest;
import tn.esprit.autoloc.incidents.dto.RideResponse;
import tn.esprit.autoloc.incidents.dto.TrustScoreResponse;
import tn.esprit.autoloc.incidents.entity.Incident;
import tn.esprit.autoloc.incidents.entity.IncidentStatus;
import tn.esprit.autoloc.incidents.entity.IncidentType;
import tn.esprit.autoloc.incidents.event.IncidentRabbitPublisher;
import tn.esprit.autoloc.incidents.repository.IncidentConfirmationRepository;
import tn.esprit.autoloc.incidents.repository.IncidentRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class IncidentService {

    private static final Logger log =
            LoggerFactory.getLogger(IncidentService.class);

    private static final int DUPLICATE_WINDOW_MINUTES = 15;
    private static final double DUPLICATE_RADIUS_METERS = 500.0;

    private final IncidentRepository repository;
    private final RideClient rideClient;
    private final AvisClient avisClient;
    private final IncidentConfirmationRepository confirmationRepository;
    private final BookingClient bookingClient;
    private final IncidentRabbitPublisher eventPublisher;

    public IncidentService(
            IncidentRepository repository,
            RideClient rideClient,
            AvisClient avisClient,
            IncidentConfirmationRepository confirmationRepository,
            BookingClient bookingClient,
            IncidentRabbitPublisher eventPublisher) {
        this.repository = repository;
        this.rideClient = rideClient;
        this.avisClient = avisClient;
        this.confirmationRepository = confirmationRepository;
        this.bookingClient = bookingClient;
        this.eventPublisher = eventPublisher;
    }

    public Incident create(Incident incident) {
        incident.setId(null);
        incident.setStatus(IncidentStatus.OPEN);
        incident.setCreatedAt(LocalDateTime.now());
        incident.setUpdatedAt(LocalDateTime.now());
        return repository.save(incident);
    }

    public Incident report(ReportIncidentRequest request) {
        RideResponse ride;

        try {
            ride = rideClient.findById(request.tripId());
        } catch (FeignException.NotFound e) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Trajet introuvable : " + request.tripId());
        } catch (FeignException e) {
            log.error("Échec de l'appel Feign vers Trajets lors du signalement", e);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Trajets est indisponible");
        }

        if (ride == null || ride.id() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Réponse invalide du service Trajets");
        }

        LocalDateTime duplicateWindowStart =
                LocalDateTime.now().minusMinutes(DUPLICATE_WINDOW_MINUTES);

        List<Incident> recentIncidents =
                repository.findByTripIdAndTypeAndCreatedAtAfter(
                        request.tripId(),
                        request.type(),
                        duplicateWindowStart);

        for (Incident existing : recentIncidents) {
            if (existing.getLatitude() != null
                    && existing.getLongitude() != null
                    && distanceInMeters(
                    request.latitude(),
                    request.longitude(),
                    existing.getLatitude(),
                    existing.getLongitude()) <= DUPLICATE_RADIUS_METERS) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Un incident similaire existe déjà : " + existing.getId());
            }
        }

        Incident incident = new Incident();
        incident.setType(request.type());
        incident.setSeverity(request.severity());
        incident.setDescription(request.description());
        incident.setLatitude(request.latitude());
        incident.setLongitude(request.longitude());
        incident.setTripId(ride.id());
        incident.setReporterId(request.reporterId());
        incident.setPriorityAnalysisStatus("PENDING");

        Incident saved = create(incident);

        eventPublisher.publishIncidentReported(saved.getId());

        return saved;
    }

    public IncidentCredibilityResponse assessCredibility(String incidentId) {
        Incident incident = findById(incidentId);
        TrustScoreResponse trustScore = null;

        if (incident.getReporterId() != null) {
            try {
                trustScore = avisClient.findTrustScore(
                        incident.getReporterId().toString());
            } catch (FeignException.NotFound e) {
                // Sans profil Avis, le déclarant est considéré comme non évalué.
            } catch (FeignException e) {
                log.error("Échec de l'appel Feign vers Avis", e);
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Le service Avis est indisponible");
            }
        }

        Double score = trustScore == null ? null : trustScore.score();
        Integer reviewCount = trustScore == null ? 0 : trustScore.reviewCount();

        String credibilityLevel;
        int requiredConfirmations;

        if (score == null) {
            credibilityLevel = "UNRATED";
            requiredConfirmations = 4;
        } else if (score >= 80) {
            credibilityLevel = "HIGH";
            requiredConfirmations = 2;
        } else if (score >= 50) {
            credibilityLevel = "MEDIUM";
            requiredConfirmations = 3;
        } else {
            credibilityLevel = "LOW";
            requiredConfirmations = 4;
        }

        long confirmations =
                confirmationRepository.countByIncidentIdAndConfirmed(
                        incidentId, true);
        long contestations =
                confirmationRepository.countByIncidentIdAndConfirmed(
                        incidentId, false);

        String communityAssessment = "PENDING";

        if (confirmations >= requiredConfirmations
                && confirmations > contestations) {
            communityAssessment = "CONFIRMED";
        } else if (contestations >= requiredConfirmations
                && contestations > confirmations) {
            communityAssessment = "CONTESTED";
        }

        return new IncidentCredibilityResponse(
                incidentId,
                incident.getReporterId(),
                score,
                reviewCount,
                credibilityLevel,
                requiredConfirmations,
                confirmations,
                contestations,
                communityAssessment);
    }

    public IncidentImpactResponse analyzeImpact(String incidentId) {
        Incident incident = findById(incidentId);
        RideResponse ride;
        List<BookingResponse> bookings;

        try {
            ride = rideClient.findById(incident.getTripId());
        } catch (FeignException e) {
            log.error(
                    "Échec de l'appel Feign vers Trajets pendant l'analyse d'impact",
                    e);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible de récupérer le trajet auprès de Trajets");
        }

        try {
            bookings = bookingClient.findAll();
        } catch (FeignException e) {
            log.error(
                    "Échec de l'appel Feign vers Reservation pendant l'analyse d'impact",
                    e);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible de récupérer les réservations auprès de Reservation");
        }

        if (ride == null || ride.id() == null
                || !Objects.equals(ride.id(), incident.getTripId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "La réponse de Trajets ne correspond pas à l'incident");
        }

        List<BookingResponse> relatedBookings = bookings.stream()
                .filter(booking -> booking.ride() != null
                        && Objects.equals(
                        booking.ride().id(),
                        incident.getTripId()))
                .toList();

        List<BookingResponse> confirmed = relatedBookings.stream()
                .filter(booking -> "CONFIRMEE".equals(booking.status()))
                .toList();

        List<BookingResponse> pending = relatedBookings.stream()
                .filter(booking -> "EN_ATTENTE".equals(booking.status()))
                .toList();

        int confirmedSeats = confirmed.stream()
                .mapToInt(booking ->
                        booking.seats() == null ? 0 : booking.seats())
                .sum();

        int pendingSeats = pending.stream()
                .mapToInt(booking ->
                        booking.seats() == null ? 0 : booking.seats())
                .sum();

        String recommendedAction = switch (incident.getSeverity()) {
            case CRITICAL -> "COORDINATE_EMERGENCY_RESPONSE";
            case HIGH -> "PRIORITIZE_CONFIRMED_PASSENGERS";
            case MEDIUM -> "MONITOR_AND_CONTACT_PASSENGERS";
            case LOW -> "ROUTINE_REVIEW";
        };

        return new IncidentImpactResponse(
                incident.getId(),
                incident.getTripId(),
                incident.getSeverity().name(),
                ride.status(),
                confirmed.size(),
                confirmedSeats,
                pending.size(),
                pendingSeats,
                recommendedAction);
    }

    public IncidentPriorityResponse analyzePriority(String incidentId) {
        IncidentCredibilityResponse credibility =
                assessCredibility(incidentId);
        IncidentImpactResponse impact =
                analyzeImpact(incidentId);

        int score = switch (impact.severity()) {
            case "CRITICAL" -> 40;
            case "HIGH" -> 30;
            case "MEDIUM" -> 20;
            default -> 10;
        };

        score += Math.min(impact.confirmedReservations() * 3, 15);
        score += Math.min(impact.confirmedSeats() * 5, 25);
        score += Math.min(impact.pendingReservations(), 10);

        score += switch (credibility.communityAssessment()) {
            case "CONFIRMED" -> 15;
            case "CONTESTED" -> -10;
            default -> 5;
        };

        score += switch (credibility.credibilityLevel()) {
            case "HIGH" -> 10;
            case "MEDIUM" -> 5;
            case "UNRATED" -> -5;
            default -> 0;
        };

        if ("CANCELLED".equalsIgnoreCase(impact.rideStatus())
                || "ANNULE".equalsIgnoreCase(impact.rideStatus())
                || "ANNULEE".equalsIgnoreCase(impact.rideStatus())) {
            score += 15;
        }

        score = Math.max(0, Math.min(score, 100));

        String priorityLevel;
        String recommendedAction;

        if (score >= 75) {
            priorityLevel = "CRITICAL";
            recommendedAction =
                    "ESCALATE_IMMEDIATELY_AND_ALERT_PASSENGERS";
        } else if (score >= 55) {
            priorityLevel = "HIGH";
            recommendedAction =
                    "PRIORITIZE_REVIEW_AND_CONTACT_CONFIRMED_PASSENGERS";
        } else if (score >= 35) {
            priorityLevel = "MEDIUM";
            recommendedAction =
                    "MONITOR_AND_REQUEST_COMMUNITY_CONFIRMATION";
        } else {
            priorityLevel = "LOW";
            recommendedAction = "ROUTINE_REVIEW";
        }

        return new IncidentPriorityResponse(
                incidentId,
                impact.tripId(),
                impact.severity(),
                impact.rideStatus(),
                impact.confirmedReservations(),
                impact.confirmedSeats(),
                impact.pendingReservations(),
                impact.pendingSeats(),
                credibility.credibilityLevel(),
                credibility.communityAssessment(),
                score,
                priorityLevel,
                recommendedAction);
    }

    public List<Incident> findAll(IncidentStatus status, IncidentType type) {
        if (status != null && type != null) {
            return repository.findByStatusAndType(status, type);
        }
        if (status != null) {
            return repository.findByStatus(status);
        }
        if (type != null) {
            return repository.findByType(type);
        }
        return repository.findAll();
    }

    public Incident findById(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Incident introuvable : " + id));
    }

    public Incident update(String id, Incident data) {
        Incident existing = findById(id);
        existing.setType(data.getType());
        existing.setSeverity(data.getSeverity());
        existing.setDescription(data.getDescription());
        existing.setLatitude(data.getLatitude());
        existing.setLongitude(data.getLongitude());
        existing.setTripId(data.getTripId());

        if (data.getStatus() != null) {
            existing.setStatus(data.getStatus());
        }

        existing.setUpdatedAt(LocalDateTime.now());
        return repository.save(existing);
    }

    public void delete(String id) {
        findById(id);
        repository.deleteById(id);
    }

    private double distanceInMeters(
            double latitude1,
            double longitude1,
            double latitude2,
            double longitude2) {
        double earthRadiusMeters = 6_371_000.0;
        double lat1 = Math.toRadians(latitude1);
        double lat2 = Math.toRadians(latitude2);
        double latDiff = Math.toRadians(latitude2 - latitude1);
        double lonDiff = Math.toRadians(longitude2 - longitude1);

        double a = Math.sin(latDiff / 2) * Math.sin(latDiff / 2)
                + Math.cos(lat1) * Math.cos(lat2)
                * Math.sin(lonDiff / 2) * Math.sin(lonDiff / 2);

        return 2 * earthRadiusMeters
                * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}