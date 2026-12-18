package tn.esprit.autoloc.fidelite.integration.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.fidelite.integration.dto.TrustScoreDto;

/** MS5 - Avis & Reputation : GET /users/{id}/trust-score (TrustScoreController de Avis). */
@FeignClient(name = "avis")
public interface AvisClient {

    @GetMapping("/users/{userId}/trust-score")
    TrustScoreDto getTrustScore(@PathVariable("userId") String userId);
}
