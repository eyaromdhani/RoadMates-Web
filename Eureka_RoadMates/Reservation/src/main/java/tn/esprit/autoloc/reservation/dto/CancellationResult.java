package tn.esprit.autoloc.reservation.dto;

import java.util.List;

public record CancellationResult(
        Long reservationId,
        String policy,
        int refundPercent,
        double amountPaid,
        double amountRefunded,
        double cancellationFee,
        List<Long> promotedReservationIds,
        String message
) { }