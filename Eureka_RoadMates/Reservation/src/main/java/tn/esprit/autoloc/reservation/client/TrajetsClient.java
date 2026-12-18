package tn.esprit.autoloc.reservation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.reservation.client.dto.RideDto;

// "trajets" = nom du service dans Eureka (load balancing automatique entre 8081 et 8091)
@FeignClient(name = "trajets", path = "/api/rides")
public interface TrajetsClient {

    @GetMapping("/{id}")
    RideDto getRide(@PathVariable("id") Long id);
}