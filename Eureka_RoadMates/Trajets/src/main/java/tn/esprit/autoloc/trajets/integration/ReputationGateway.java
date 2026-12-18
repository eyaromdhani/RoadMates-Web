package tn.esprit.autoloc.trajets.integration;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.trajets.client.ReputationClient;
import tn.esprit.autoloc.trajets.client.dto.TrustScoreDto;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReputationGateway {

    private final ReputationClient client;

    /**
     * Score de confiance du conducteur. Vide si le conducteur n'a pas encore d'avis (404)
     * ou si Avis est indisponible : on laisse alors publier (échec "ouvert") en le journalisant.
     */
    public Optional<TrustScoreDto> trustScore(String userId) {
        try {
            return Optional.ofNullable(client.trustScore(userId));
        } catch (FeignException.NotFound e) {
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("Avis indisponible, contrôle de réputation ignoré pour {} : {}", userId, e.getMessage());
            return Optional.empty();
        }
    }
}
