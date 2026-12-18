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
    private Routing routing = new Routing();

    @Getter @Setter
    public static class Routing {
        /** Publie par MS2 (Reservation), consomme par Fidelite. */
        private String bookingConfirmed = "booking.confirmed";
        /** Publie par MS5 (Avis), consomme par Fidelite. */
        private String reviewSubmitted = "review.created";   // cle publiee par Avis
        /** Publie par Fidelite, consomme par MS3 (Paiement). */
        private String rewardRedeemed = "reward.redeemed";
    }
}
