package tn.esprit.autoloc.fidelite.integration.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.fidelite.integration.dto.RideDto;

/** MS1 - Trajets. name = spring.application.name enregistre dans Eureka. */
@FeignClient(name = "trajets")
public interface TrajetsClient {

    @GetMapping("/api/rides/{id}")
    RideDto getRide(@PathVariable("id") String id);
}
