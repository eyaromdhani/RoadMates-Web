package tn.esprit.autoloc.avis.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.avis.client.dto.RideDto;
import tn.esprit.autoloc.avis.client.dto.VehicleDto;

import java.util.List;

@FeignClient(name = "${clients.trajets.name}", contextId = "trajetsClient")
public interface TrajetsClient {

    @GetMapping("/api/rides/{id}")
    RideDto getRide(@PathVariable("id") String id);

    @GetMapping("/api/rides/driver/{driverId}")
    List<RideDto> getRidesByDriver(@PathVariable("driverId") String driverId);

    @GetMapping("/api/vehicles/{id}")
    VehicleDto getVehicle(@PathVariable("id") String id);
}