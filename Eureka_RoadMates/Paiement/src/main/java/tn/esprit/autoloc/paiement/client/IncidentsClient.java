package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.paiement.client.dto.IncidentDto;
import java.util.List;

@FeignClient(name = "incidents")
public interface IncidentsClient {

    @GetMapping("/incidents")
    List<IncidentDto> findByStatus(@RequestParam(value = "status", required = false) String status);
}
