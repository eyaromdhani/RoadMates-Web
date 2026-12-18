package tn.esprit.autoloc.avis.entity;

public enum RightStatus {
    PENDING,    // droit accordé, avis pas encore déposé
    USED,       // avis déposé
    EXPIRED,    // délai dépassé
    CANCELLED   // réservation annulée
}