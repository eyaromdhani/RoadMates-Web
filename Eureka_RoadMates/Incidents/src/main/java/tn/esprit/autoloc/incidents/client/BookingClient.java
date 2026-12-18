package tn.esprit.autoloc.incidents.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import tn.esprit.autoloc.incidents.dto.BookingResponse;

import java.util.List;

@FeignClient(name = "reservation", path = "/bookings")
public interface BookingClient {
    @GetMapping
    List<BookingResponse> findAll();
}