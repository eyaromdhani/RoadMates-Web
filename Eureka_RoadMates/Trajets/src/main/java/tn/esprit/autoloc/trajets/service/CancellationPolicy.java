package tn.esprit.autoloc.trajets.service;

/**
 * Politique d'annulation du conducteur.
 * - aucun passager confirmé  : annulation libre, sans pénalité
 * - 24 h ou plus avant       : libre
 * - entre 2 h et 24 h        : pénalité "LATE"      = 10 + 5 points par passager (max 50)
 * - moins de 2 h             : pénalité "VERY_LATE" = 30 + 10 points par passager (max 100)
 */
public final class CancellationPolicy {

    public record Result(String policy, int penaltyPoints) { }

    private CancellationPolicy() { }

    public static Result evaluate(double hoursBeforeDeparture, int confirmedBookings) {
        if (confirmedBookings <= 0 || hoursBeforeDeparture >= 24) {
            return new Result("FREE", 0);
        }
        if (hoursBeforeDeparture >= 2) {
            return new Result("LATE", Math.min(50, 10 + 5 * confirmedBookings));
        }
        return new Result("VERY_LATE", Math.min(100, 30 + 10 * confirmedBookings));
    }
}
