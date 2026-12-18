package tn.esprit.autoloc.trajets.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.trajets.client.dto.BookingSummary;

/** Appels synchrones vers le microservice Reservation (nom Eureka réglable). */
@FeignClient(name = "${clients.reservation.name:reservation}", url = "${clients.reservation.url:}")
public interface ReservationClient {

    @GetMapping("/bookings/ride/{rideId}/summary")
    BookingSummary summary(@PathVariable("rideId") Long rideId);
}
