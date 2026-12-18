package tn.esprit.autoloc.reservation.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.reservation.client.dto.PaymentDto;
import tn.esprit.autoloc.reservation.client.dto.PaymentRequestDto;

import java.util.UUID;

@FeignClient(name = "paiement", path = "/payments")
public interface PaiementClient {

    // Le payeur est identifié par le header X-User-Id (comme l'exige Paiement)
    @PostMapping
    PaymentDto pay(@RequestHeader("X-User-Id") String payerId,
                   @RequestBody PaymentRequestDto request);

    // DELETE = remboursement dans le ms Paiement
    @DeleteMapping("/{paymentId}")
    PaymentDto refund(@RequestHeader("X-User-Id") String payerId,
                      @PathVariable("paymentId") UUID paymentId);
}