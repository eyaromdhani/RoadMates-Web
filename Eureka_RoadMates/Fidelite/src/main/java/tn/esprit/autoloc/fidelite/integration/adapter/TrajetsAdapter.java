package tn.esprit.autoloc.fidelite.integration.adapter;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.client.TrajetsClient;
import tn.esprit.autoloc.fidelite.integration.dto.RideDto;

@Slf4j
@Component
@RequiredArgsConstructor
public class TrajetsAdapter {
    private final TrajetsClient client;

    /** MS1 est la source de verite d'un trajet : si elle ne repond pas, on ne peut pas crediter de points. */
    public RideDto getRideOrFail(String rideId) {
        try {
            return client.getRide(rideId);
        } catch (FeignException.NotFound e) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Trajet introuvable dans MS1 : " + rideId);
        } catch (FeignException e) {
            log.error("Appel MS1 (trajets) en echec : {}", e.getMessage());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Trajets est indisponible, reessayez plus tard.");
        }
    }
}
