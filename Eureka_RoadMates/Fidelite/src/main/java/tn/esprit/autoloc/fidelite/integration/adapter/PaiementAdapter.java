package tn.esprit.autoloc.fidelite.integration.adapter;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.client.PaiementClient;
import tn.esprit.autoloc.fidelite.integration.dto.WalletDto;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaiementAdapter {
    private static final String CREDIT_CURRENCY = "TND";   // les recompenses sont exprimees en DT

    private final PaiementClient client;

    /**
     * Garantit que le credit en DT pourra etre verse : on ne debite jamais de points
     * si le portefeuille de l'utilisateur n'existe pas, n'est pas utilisable ou n'est pas en dinars.
     */
    public WalletDto requireCreditableWallet(String userId) {
        WalletDto wallet;
        try {
            wallet = client.getWalletOf(userId);
        } catch (FeignException.NotFound e) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Aucun portefeuille Paiement pour l'utilisateur " + userId + " : echange impossible.");
        } catch (FeignException e) {
            log.error("Appel MS3 (paiement) en echec : {}", e.getMessage());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le service Paiement est indisponible, vos points n'ont pas ete debites.");
        }
        if (wallet == null || !wallet.isActive()) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Le portefeuille de l'utilisateur " + userId + " n'est pas utilisable : echange impossible.");
        }
        if (wallet.currency() != null && !CREDIT_CURRENCY.equalsIgnoreCase(wallet.currency())) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Le portefeuille est en " + wallet.currency() + " alors que la recompense est en DT (TND).");
        }
        return wallet;
    }
}