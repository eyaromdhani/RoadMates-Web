package tn.esprit.autoloc.fidelite.integration.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import tn.esprit.autoloc.fidelite.integration.dto.DepositRequest;
import tn.esprit.autoloc.fidelite.integration.dto.WalletDto;

/**
 * MS3 - Paiement. Son WalletController identifie le proprietaire du portefeuille
 * par l'en-tete X-User-Id (pas par un parametre d'URL).
 */
@FeignClient(name = "paiement")
public interface PaiementClient {

    @GetMapping("/wallets/me")
    WalletDto getWalletOf(@RequestHeader("X-User-Id") String userId);

    /** Credite le portefeuille (utilise pour verser le credit d'une recompense echangee). */
    @PostMapping("/wallets/me/deposit")
    WalletDto deposit(@RequestHeader("X-User-Id") String userId, @RequestBody DepositRequest request);
}