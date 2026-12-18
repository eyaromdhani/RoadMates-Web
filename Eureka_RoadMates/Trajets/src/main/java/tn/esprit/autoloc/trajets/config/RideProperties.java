package tn.esprit.autoloc.trajets.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Règles métier réglables dans application.properties (préfixe "rides"). */
@Data
@Component
@ConfigurationProperties(prefix = "rides")
public class RideProperties {

    /** Publication : note moyenne minimale du conducteur (appliquée seulement s'il a assez d'avis). */
    private double minRating = 2.5;
    /** Publication : nombre d'avis à partir duquel la note est prise en compte. */
    private int minReviews = 5;
    /** Publication : le départ doit être au moins dans X minutes. */
    private int minLeadMinutes = 30;
    /** Publication : deux trajets du même conducteur doivent être espacés d'au moins X heures. */
    private int overlapHours = 3;
    /** Démarrage : possible au plus tôt X minutes avant l'heure de départ. */
    private int startEarlyMinutes = 60;
}
