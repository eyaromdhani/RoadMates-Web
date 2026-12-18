package tn.esprit.autoloc.trajets.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Réponse de Reservation : GET /bookings/ride/{rideId}/summary */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BookingSummary(Long rideId, int confirmedBookings, int seatsBooked, List<BookingLine> bookings) {

    public BookingSummary {
        bookings = bookings == null ? List.of() : bookings;
    }

    public static BookingSummary empty(Long rideId) {
        return new BookingSummary(rideId, 0, 0, List.of());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BookingLine(Long bookingId, String passengerId, int seats, String status) { }
}
