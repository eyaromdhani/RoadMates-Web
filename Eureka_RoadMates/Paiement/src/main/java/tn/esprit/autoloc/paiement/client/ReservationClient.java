package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.paiement.client.dto.ReservationDto;

@FeignClient(name = "reservation")
public interface ReservationClient {

    @GetMapping("/bookings/{id}")
    ReservationDto getBooking(@PathVariable("id") Long id);

    @PatchMapping("/bookings/{id}/status")
    ReservationDto updateStatus(@PathVariable("id") Long id, @RequestParam("value") String status);
}
