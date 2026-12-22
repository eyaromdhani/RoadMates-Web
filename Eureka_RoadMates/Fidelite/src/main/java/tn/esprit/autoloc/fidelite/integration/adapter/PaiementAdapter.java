package tn.esprit.autoloc.fidelite.integration.adapter;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.client.PaiementClient;
import tn.esprit.autoloc.fidelite.integration.dto.DepositRequest;
import tn.esprit.autoloc.fidelite.integration.dto.WalletDto;

import java.math.BigDecimal;
import java.math.RoundingMode;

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

    /** Paiement a repondu par une erreur : on est certain qu'AUCUN credit n'a ete verse. */
    public static class CreditRefusedException extends BusinessException {
        public CreditRefusedException(HttpStatus status, String message) {
            super(status, message);
        }
    }

    /**
     * Verse le credit d'une recompense sur le portefeuille (POST /wallets/me/deposit de MS3).
     * - reponse d'erreur de Paiement : CreditRefusedException (rien n'a ete credite, les points peuvent etre rendus) ;
     * - aucune reponse (delai depasse, connexion coupee) : le resultat est INCONNU, on ne rend surtout pas les points
     *   au risque de payer deux fois ; BusinessException 503 simple.
     */
    public void creditWallet(String userId, BigDecimal amount, String description) {
        try {
            client.deposit(userId, new DepositRequest(amount.setScale(2, RoundingMode.HALF_UP), description));
        } catch (FeignException e) {
            if (e.status() > 0) {
                log.error("Paiement a refuse le credit de {} DT pour {} : HTTP {}", amount, userId, e.status());
                throw new CreditRefusedException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Paiement a refuse le credit (HTTP " + e.status() + ").");
            }
            log.error("Paiement n'a pas repondu au credit de {} DT pour {} : resultat inconnu ({})", amount, userId, e.getMessage());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Paiement n'a pas repondu a temps : verifiez votre portefeuille avant de reessayer, le credit a peut-etre ete verse.");
        }
    }
}