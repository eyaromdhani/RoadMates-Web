package tn.esprit.autoloc.avis.service;

import tn.esprit.autoloc.avis.entity.TrustScore;

public final class TrustLevel {

    private TrustLevel() {}

    public static String of(TrustScore ts) {
        if (ts == null || ts.getReviewCount() == 0) return "NOUVEAU";
        if (ts.getScore() >= 80) return "FIABLE";
        if (ts.getScore() >= 50) return "MOYEN";
        return "A_SURVEILLER";
    }
}