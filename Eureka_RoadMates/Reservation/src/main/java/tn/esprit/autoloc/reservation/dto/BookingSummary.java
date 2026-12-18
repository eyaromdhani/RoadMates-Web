package tn.esprit.autoloc.reservation.dto;

import java.util.List;

// Réponse attendue par Trajets : GET /bookings/ride/{rideId}/summary (rideId = id du trajet dans Trajets)
public record BookingSummary(Long rideId, int confirmedBookings, int seatsBooked, List<BookingLine> bookings) {
    public record BookingLine(Long bookingId, String passengerId, int seats, String status) { }
}
