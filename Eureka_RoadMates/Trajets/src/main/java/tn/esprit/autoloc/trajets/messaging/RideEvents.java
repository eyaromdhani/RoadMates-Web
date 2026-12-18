package tn.esprit.autoloc.trajets.messaging;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Événements PUBLIÉS par Trajets (exchange roadmates.events). */
public final class RideEvents {
    private RideEvents() { }

    /** ride.published : Reservation met à jour son index de recherche. */
    public record Published(String eventId, Long rideId, String driverId, String fromCity, String toCity,
                            LocalDateTime departureAt, int seats, BigDecimal pricePerSeat, LocalDateTime occurredAt) { }

    public record CancelledBooking(Long bookingId, String passengerId, int seats, BigDecimal refundAmount) { }

    /** ride.cancelled : Reservation annule les réservations, Paiement rembourse, Notification prévient. */
    public record Cancelled(String eventId, Long rideId, String driverId, String reason, String policy,
                            int penaltyPoints, List<CancelledBooking> bookings, LocalDateTime occurredAt) { }

    /** ride.completed : Paiement libère l'argent, Fidélité attribue les points. */
    public record Completed(String eventId, Long rideId, String driverId, String fromCity, String toCity,
                            int seatsBooked, double occupancyRate, BigDecimal revenue,
                            List<String> passengerIds, LocalDateTime occurredAt) { }

    /** ride.suspended : Reservation bloque les nouvelles réservations. */
    public record Suspended(String eventId, Long rideId, String driverId, String incidentId, String severity,
                            String previousStatus, LocalDateTime occurredAt) { }

    /** ride.resumed : le trajet redevient réservable. */
    public record Resumed(String eventId, Long rideId, String driverId, LocalDateTime occurredAt) { }

    /** ride.updated : Reservation met à jour son index et demande la reconfirmation si l'horaire change. */
    public record Updated(String eventId, String type, Long rideId, String driverId, String fromCity, String toCity,
                          LocalDateTime departureDatetime, LocalDateTime previousDepartureDatetime,
                          Integer seatsTotal, BigDecimal pricePerSeat, String status, LocalDateTime occurredAt) { }
}
