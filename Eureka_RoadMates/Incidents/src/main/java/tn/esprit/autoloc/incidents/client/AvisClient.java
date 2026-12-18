package tn.esprit.autoloc.incidents.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.incidents.dto.TrustScoreResponse;

@FeignClient(name = "avis")
public interface AvisClient {

    @GetMapping("/users/{id}/trust-score")
    TrustScoreResponse findTrustScore(@PathVariable("id") String userId);
}