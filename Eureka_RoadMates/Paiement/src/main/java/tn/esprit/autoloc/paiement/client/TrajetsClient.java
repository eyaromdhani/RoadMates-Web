package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.paiement.client.dto.RideDto;

@FeignClient(name = "trajets")
public interface TrajetsClient {

    @GetMapping("/api/rides/{id}")
    RideDto getRide(@PathVariable("id") Long id);
}
