package tn.esprit.autoloc.trajets.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.trajets.client.dto.TrustScoreDto;

/** Appels synchrones vers le microservice Avis (endpoint déjà existant). */
@FeignClient(name = "${clients.avis.name:Avis}")
public interface ReputationClient {

    @GetMapping("/users/{id}/trust-score")
    TrustScoreDto trustScore(@PathVariable("id") String userId);
}
