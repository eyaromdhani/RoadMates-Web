package tn.esprit.autoloc.incidents.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.incidents.dto.RideResponse;

@FeignClient(name = "Trajets", path = "/api/rides")
public interface RideClient {

    @GetMapping("/{id}")
    RideResponse findById(@PathVariable("id") Long id);
}