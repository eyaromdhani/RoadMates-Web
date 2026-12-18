package tn.esprit.autoloc.avis.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsUnknownBookingFailureToNotFoundAndDocumentsLimitation() {
        ResponseEntity<Map<String, Object>> response = handler.handleBookingNotFound(
                new BookingNotFoundException("999999", new IllegalStateException("HTTP 500")));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(404, response.getBody().get("status"));
        assertEquals("Réservation introuvable : 999999", response.getBody().get("message"));
        assertEquals(true, response.getBody().containsKey("limite"));
    }

    @Test
    void mapsCircuitBreakerFallbackToServiceUnavailable() {
        ResponseEntity<Map<String, Object>> response = handler.handleRemoteServiceUnavailable(
                new RemoteServiceUnavailableException("reservation", "GET /bookings/1",
                        new IllegalStateException("Circuit ouvert")));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("reservation GET /bookings/1", response.getBody().get("appel"));
    }
}
