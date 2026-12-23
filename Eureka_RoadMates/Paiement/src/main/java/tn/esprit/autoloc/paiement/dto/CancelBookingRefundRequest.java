package tn.esprit.autoloc.paiement.dto;

import jakarta.validation.constraints.Size;

public record CancelBookingRefundRequest(
        boolean cancelledByDriver,
        @Size(max = 300) String reason) { }
