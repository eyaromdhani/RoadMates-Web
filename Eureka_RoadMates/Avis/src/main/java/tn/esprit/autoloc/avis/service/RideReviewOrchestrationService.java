package tn.esprit.autoloc.avis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.avis.client.InterServiceCallExecutor;
import tn.esprit.autoloc.avis.client.NotificationBridge;
import tn.esprit.autoloc.avis.client.ReservationClient;
import tn.esprit.autoloc.avis.client.TrajetsClient;
import tn.esprit.autoloc.avis.client.dto.BookingDto;
import tn.esprit.autoloc.avis.client.dto.RideDto;
import tn.esprit.autoloc.avis.dto.RideReminderSummaryDto;
import tn.esprit.autoloc.avis.dto.RideReviewClosureDto;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RideReviewOrchestrationService {

    private final TrajetsClient trajetsClient;
    private final ReservationClient reservationClient;
    private final InterServiceCallExecutor interServiceCallExecutor;
    private final ReviewRightRepository reviewRightRepository;
    private final NotificationBridge notificationBridge;

    @Value("${reviews.ride.completed-status:COMPLETED}")
    private String completedRideStatus;

    @Value("${reviews.right.expiration-days:7}")
    private int expirationDays;

    @Value("${bookings.dashboard.counted-statuses:TERMINEE,CONFIRMEE,CONFIRMED,COMPLETED}")
    private List<String> eligibleBookingStatuses;

    @Value("${bookings.cancelled-statuses:ANNULEE,CANCELLED}")
    private List<String> cancelledBookingStatuses;

    /**
     * F3 : Clôture d'évaluation d'un trajet (Trajets + Réservation + Notification).
     * Vérifie que le trajet est terminé, génère les droits réciproques pour tous les passagers
     * éligibles et notifie chaque participant via le MS Notification.
     */
    public RideReviewClosureDto closeReviewsForRide(String rideId) {
        RideDto ride = interServiceCallExecutor.execute(
                "trajets", "GET /api/rides/" + rideId, () -> trajetsClient.getRide(rideId));

        if (ride.getStatus() == null || !completedRideStatus.equalsIgnoreCase(ride.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le trajet n'est pas terminé (statut actuel : " + ride.getStatus() + ")");
        }
        if (ride.getDriverId() == null || ride.getDriverId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Conducteur introuvable pour le trajet " + rideId);
        }

        List<BookingDto> bookings = interServiceCallExecutor.execute(
                "reservation", "GET /bookings?rideId=" + rideId,
                () -> reservationClient.getBookingsByRide(rideId));

        List<ReviewRight> created = new ArrayList<>();
        String routeLabel = formatRoute(ride);

        for (BookingDto booking : bookings) {
            if (!isEligibleBooking(booking.getStatus()) || booking.getPassengerId() == null) {
                continue;
            }
            addIfMissing(created, rideId, booking.getId(), booking.getPassengerId(), ride.getDriverId());
            addIfMissing(created, rideId, booking.getId(), ride.getDriverId(), booking.getPassengerId());
        }

        int notificationsSent = 0;
        for (ReviewRight right : created) {
            boolean sent = notificationBridge.send(
                    right.getReviewerId(),
                    "REVIEW_AVAILABLE",
                    "Évaluez votre trajet " + routeLabel,
                    "Le trajet " + routeLabel + " est terminé. Vous avez " + expirationDays + " jours pour laisser votre avis.",
                    right.getId());
            if (sent) {
                notificationsSent++;
            }
        }

        return RideReviewClosureDto.builder()
                .rideId(rideId)
                .rideStatus(ride.getStatus())
                .rightsCreated(created.size())
                .notificationsSent(notificationsSent)
                .rights(created)
                .build();
    }

    /**
     * F4 : Relance & synchronisation des avis en attente pour un trajet (Trajets + Réservation + Notification).
     * Annule les droits dont la réservation a été annulée entre-temps, et envoie une relance
     * personnalisée via le MS Notification pour les droits encore valides.
     */
    public RideReminderSummaryDto remindPendingForRide(String rideId) {
        RideDto ride = interServiceCallExecutor.execute(
                "trajets", "GET /api/rides/" + rideId, () -> trajetsClient.getRide(rideId));

        List<BookingDto> bookings = interServiceCallExecutor.execute(
                "reservation", "GET /bookings?rideId=" + rideId,
                () -> reservationClient.getBookingsByRide(rideId));

        Map<String, String> bookingStatusById = bookings.stream()
                .filter(b -> b.getId() != null)
                .collect(Collectors.toMap(BookingDto::getId, b -> b.getStatus() == null ? "" : b.getStatus(), (a, b) -> b));

        List<ReviewRight> pending = reviewRightRepository.findByRideIdAndStatus(rideId, RightStatus.PENDING);
        String routeLabel = formatRoute(ride);

        int cancelled = 0;
        int reminded = 0;
        int failed = 0;

        for (ReviewRight right : pending) {
            String bookingStatus = right.getBookingId() == null ? null : bookingStatusById.get(right.getBookingId());
            if (bookingStatus != null && isCancelledBooking(bookingStatus)) {
                right.setStatus(RightStatus.CANCELLED);
                reviewRightRepository.save(right);
                cancelled++;
                continue;
            }

            boolean sent = notificationBridge.send(
                    right.getReviewerId(),
                    "REVIEW_REMINDER",
                    "Rappel d'avis · " + routeLabel,
                    "N'oubliez pas de laisser votre avis pour le trajet " + routeLabel + ".",
                    right.getId());
            if (sent) {
                right.setReminderSent(true);
                reviewRightRepository.save(right);
                reminded++;
            } else {
                failed++;
            }
        }

        return RideReminderSummaryDto.builder()
                .rideId(rideId)
                .pendingChecked(pending.size())
                .cancelledRights(cancelled)
                .remindedCount(reminded)
                .failedNotifications(failed)
                .build();
    }

    private void addIfMissing(List<ReviewRight> created, String rideId, String bookingId,
                              String reviewerId, String revieweeId) {
        if (reviewRightRepository.findByRideIdAndReviewerIdAndRevieweeId(rideId, reviewerId, revieweeId).isPresent()) {
            return;
        }
        ReviewRight right = new ReviewRight();
        right.setBookingId(bookingId);
        right.setRideId(rideId);
        right.setReviewerId(reviewerId);
        right.setRevieweeId(revieweeId);
        right.setStatus(RightStatus.PENDING);
        right.setCreatedAt(new Date());
        right.setExpiresAt(Date.from(Instant.now().plus(expirationDays, ChronoUnit.DAYS)));
        created.add(reviewRightRepository.save(right));
    }

    private boolean isEligibleBooking(String status) {
        if (status == null) return false;
        return eligibleBookingStatuses.stream().anyMatch(s -> s.trim().equalsIgnoreCase(status));
    }

    private boolean isCancelledBooking(String status) {
        if (status == null) return false;
        return cancelledBookingStatuses.stream().anyMatch(s -> s.trim().equalsIgnoreCase(status));
    }

    private String formatRoute(RideDto ride) {
        String from = ride.getFromCity() == null ? "Départ" : ride.getFromCity();
        String to = ride.getToCity() == null ? "Arrivée" : ride.getToCity();
        return from + " → " + to;
    }
}
