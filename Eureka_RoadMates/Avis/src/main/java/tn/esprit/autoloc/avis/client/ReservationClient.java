package tn.esprit.autoloc.avis.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.avis.client.dto.BookingDto;
import tn.esprit.autoloc.avis.client.dto.RideIndexDto;

import java.util.List;

@FeignClient(name = "${clients.reservation.name}", contextId = "reservationClient")
public interface ReservationClient {

    @GetMapping("/bookings/{id}")
    BookingDto getBooking(@PathVariable("id") String id);

    @GetMapping("/bookings")
    List<BookingDto> getBookingsByRide(@RequestParam("rideId") String rideId);

    @GetMapping("/search/rides/{id}")
    RideIndexDto getRide(@PathVariable("id") String id);

    @GetMapping("/search/rides/find")
    List<RideIndexDto> findRides(@RequestParam("departure") String departure,
                                 @RequestParam("arrival") String arrival,
                                 @RequestParam("seats") int seats);
}