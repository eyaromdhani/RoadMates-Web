package tn.esprit.autoloc.fidelite.integration.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import tn.esprit.autoloc.fidelite.integration.dto.WalletDto;

/**
 * MS3 - Paiement. Son WalletController expose GET /wallets/me : le proprietaire du
 * portefeuille est identifie par l'en-tete X-User-Id (pas par un parametre d'URL).
 */
@FeignClient(name = "paiement")
public interface PaiementClient {

    @GetMapping("/wallets/me")
    WalletDto getWalletOf(@RequestHeader("X-User-Id") String userId);
}