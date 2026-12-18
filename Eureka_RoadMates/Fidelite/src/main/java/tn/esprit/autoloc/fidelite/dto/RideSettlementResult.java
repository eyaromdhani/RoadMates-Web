package tn.esprit.autoloc.fidelite.dto;

import tn.esprit.autoloc.fidelite.entity.Role;

import java.util.List;

/** Bilan du reglement des points d'un trajet termine. */
public record RideSettlementResult(String rideId, String rideStatus, String route,
                                   int totalPointsAwarded, List<Entry> entries) {

    public enum Outcome { AWARDED, ALREADY_SETTLED, SKIPPED }

    public record Entry(String userId, Role role, Outcome outcome,
                        int basePoints, int roleBonus, int trustBonus, int totalPoints, String reason) {

        public static Entry awarded(String userId, Role role, int base, int roleBonus, int trustBonus) {
            return new Entry(userId, role, Outcome.AWARDED, base, roleBonus, trustBonus,
                    base + roleBonus + trustBonus, null);
        }

        public static Entry alreadySettled(String userId, Role role) {
            return new Entry(userId, role, Outcome.ALREADY_SETTLED, 0, 0, 0, 0, "Points deja attribues pour ce trajet");
        }

        public static Entry skipped(String userId, Role role, String reason) {
            return new Entry(userId, role, Outcome.SKIPPED, 0, 0, 0, 0, reason);
        }
    }
}
