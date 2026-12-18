package tn.esprit.autoloc.trajets.entity;

public enum RideStatus {
    OPEN, FULL, STARTED, COMPLETED, CANCELLED, SUSPENDED;

    /** Trajet encore modifiable / annulable : pas démarré, pas terminé, pas annulé. */
    public boolean isBookable() {
        return this == OPEN || this == FULL;
    }

    /** Trajet "actif" pour le conducteur (sert à détecter les chevauchements d'horaires). */
    public boolean isActive() {
        return this == OPEN || this == FULL || this == STARTED || this == SUSPENDED;
    }

}
