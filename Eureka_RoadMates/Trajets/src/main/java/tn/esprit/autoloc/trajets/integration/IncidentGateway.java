package tn.esprit.autoloc.trajets.integration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.trajets.client.IncidentClient;
import tn.esprit.autoloc.trajets.client.dto.IncidentDto;

import java.util.Collection;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class IncidentGateway {

    private static final Set<String> UNRESOLVED = Set.of("OPEN", "UNDER_REVIEW");

    private final IncidentClient client;

    /**
     * Incidents non résolus, de la gravité demandée, rattachés à l'un des trajets donnés.
     * Si Incidents est indisponible, la liste est vide (échec "ouvert") et l'erreur est journalisée.
     */
    public List<IncidentDto> unresolvedOnTrips(Collection<Long> tripIds, Set<String> severities) {
        if (tripIds == null || tripIds.isEmpty()) {
            return List.of();
        }
        try {
            return client.list(null).stream()
                    .filter(i -> i.tripId() != null && tripIds.contains(i.tripId()))
                    .filter(i -> i.status() != null && UNRESOLVED.contains(i.status()))
                    .filter(i -> i.severity() != null && severities.contains(i.severity()))
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Incidents indisponible, contrôle de sécurité ignoré : {}", e.getMessage());
            return List.of();
        }
    }
}
