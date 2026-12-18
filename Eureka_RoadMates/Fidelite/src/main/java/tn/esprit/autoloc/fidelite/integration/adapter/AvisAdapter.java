package tn.esprit.autoloc.fidelite.integration.adapter;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.integration.client.AvisClient;
import tn.esprit.autoloc.fidelite.integration.dto.TrustScoreDto;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AvisAdapter {
    private final AvisClient client;

    /**
     * Le bonus de reputation est facultatif : si MS5 est absent ou ne connait pas l'utilisateur,
     * on degrade gracieusement (pas de bonus) au lieu de bloquer l'attribution des points.
     */
    public Optional<TrustScoreDto> findTrustScore(String userId) {
        try {
            return Optional.ofNullable(client.getTrustScore(userId));
        } catch (FeignException.NotFound e) {
            return Optional.empty();
        } catch (FeignException e) {
            log.warn("MS5 (avis) indisponible, aucun bonus de reputation pour {} : {}", userId, e.getMessage());
            return Optional.empty();
        }
    }
}
