package tn.esprit.autoloc.trajets.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.trajets.client.dto.IncidentDto;

import java.util.List;

/** Appels synchrones vers le microservice Incidents (endpoint déjà existant). */
@FeignClient(name = "${clients.incidents.name:Incidents}")
public interface IncidentClient {

    @GetMapping("/incidents")
    List<IncidentDto> list(@RequestParam(value = "status", required = false) String status);
}
