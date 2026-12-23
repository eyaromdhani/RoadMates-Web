package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.paiement.client.dto.ReservationDto;
import java.math.BigDecimal;
import java.util.UUID;

@FeignClient(name = "reservation")
public interface ReservationClient {

    @GetMapping("/bookings/{id}")
    ReservationDto getBooking(@PathVariable("id") Long id);

    @PostMapping("/bookings/{id}/payment-confirmed")
    ReservationDto confirmPaid(@PathVariable("id") Long id, @RequestParam("paymentId") UUID paymentId,
                               @RequestParam("amount") BigDecimal amount);

    @PostMapping("/bookings/{id}/payment-refunded")
    ReservationDto cancelRefunded(@PathVariable("id") Long id, @RequestParam("amount") BigDecimal amount);
}
