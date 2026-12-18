package tn.esprit.autoloc.reservation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.esprit.autoloc.reservation.client.dto.TrustScoreDto;

@FeignClient(name = "avis")
public interface AvisClient {

    @GetMapping("/users/{id}/trust-score")
    TrustScoreDto getTrustScore(@PathVariable("id") String userId);
}