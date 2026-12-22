package tn.esprit.autoloc.fidelite.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Topologie RabbitMQ partagee entre microservices (prefixe fidelite.messaging). */
@Getter @Setter
@Component
@ConfigurationProperties(prefix = "fidelite.messaging")
public class MessagingProperties {

    private String exchange = "roadmates.events";
    /** Exchange sur lequel MS5 (Avis) publie ses evenements (review.created...). */
    private String avisExchange = "avis.events";
    private Routing routing = new Routing();

    @Getter @Setter
    public static class Routing {
        /** Publie par MS2 (Reservation), consomme par Fidelite. */
        private String bookingConfirmed = "booking.confirmed";
        /** Publie par MS5 (Avis), consomme par Fidelite. */
        private String reviewSubmitted = "review.created";   // cle publiee par Avis
        /** Publie par MS1 (Trajets) a la fin d'un trajet : declenche le reglement automatique des points. */
        private String rideCompleted = "ride.completed";
        /** Publie par MS2 (Reservation) : un passager qui annule ne doit plus gagner de points. */
        private String bookingCancelled = "booking.cancelled";
        /** Publie par Fidelite, consomme par MS3 (Paiement). */
        private String rewardRedeemed = "reward.redeemed";
    }
}