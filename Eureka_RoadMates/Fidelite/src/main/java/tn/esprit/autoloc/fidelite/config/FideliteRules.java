package tn.esprit.autoloc.fidelite.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Regles metier de Fidelite, ajustables dans application.properties (prefixe fidelite.rules). */
@Getter @Setter
@Component
@ConfigurationProperties(prefix = "fidelite.rules")
public class FideliteRules {

    /** Statut renvoye par MS1 (Trajets) pour un trajet termine. */
    private String rideCompletedStatus = "COMPLETED";

    /** Bonus conducteur : points par passager transporte... */
    private int driverBonusPerPassenger = 2;
    /** ...plafonne a ce nombre de passagers. */
    private int driverBonusMaxPassengers = 4;

    private Trust trust = new Trust();
    private Redeem redeem = new Redeem();

    /** Bonus de reputation base sur le TrustScore de MS5 (Avis). */
    @Getter @Setter
    public static class Trust {
        private int minReviews = 3;
        private double tier1Rating = 4.5;
        private int tier1BonusPercent = 20;
        private double tier2Rating = 4.0;
        private int tier2BonusPercent = 10;
    }

    /** Plafond de credit echangeable sur une periode glissante (anti-abus). */
    @Getter @Setter
    public static class Redeem {
        private BigDecimal capDt = new BigDecimal("100");
        private int capWindowDays = 30;
        /**
         * true : Fidelite verse elle-meme le credit via POST /wallets/me/deposit de Paiement (Paiement n'ecoute pas
         * reward.redeemed) ; dans ce cas l'evenement n'est pas publie. false : seul l'evenement est publie.
         */
        private boolean creditWalletDirectly = true;
    }
}