package tn.esprit.autoloc.trajets.dto;

import tn.esprit.autoloc.trajets.client.dto.BookingSummary;

import java.math.BigDecimal;
import java.util.List;

/** Bilan renvoyé au conducteur après annulation d'un trajet. */
public record CancellationReport(Long rideId, String policy, double hoursBeforeDeparture,
                                 int affectedBookings, BigDecimal totalRefund, int penaltyPoints,
                                 String message, List<BookingSummary.BookingLine> bookings) { }
