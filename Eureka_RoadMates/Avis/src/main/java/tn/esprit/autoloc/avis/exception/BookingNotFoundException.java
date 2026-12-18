package tn.esprit.autoloc.avis.exception;

public class BookingNotFoundException extends RuntimeException {

    public BookingNotFoundException(String bookingId, Throwable cause) {
        super("Réservation introuvable : " + bookingId, cause);
    }
}
