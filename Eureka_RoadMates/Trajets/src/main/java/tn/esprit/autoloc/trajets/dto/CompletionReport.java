package tn.esprit.autoloc.trajets.dto;

import java.math.BigDecimal;

/** Bilan renvoyé au conducteur à la fin d'un trajet. */
public record CompletionReport(Long rideId, int seatsBooked, int seatsTotal, double occupancyRate,
                               BigDecimal revenue, int passengers, boolean passengerDataAvailable) { }
