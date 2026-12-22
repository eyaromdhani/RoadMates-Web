package tn.esprit.autoloc.fidelite.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.config.FideliteRules;
import tn.esprit.autoloc.fidelite.entity.PointTransaction;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.adapter.PaiementAdapter;

import java.util.UUID;

/**
 * Echange de points contre du credit Wallet. Orchestration en 4 temps :
 * <ol>
 *   <li>controles locaux (solde, recompense active, plafond de credit) - echec rapide ;</li>
 *   <li>MS3 Paiement (OpenFeign) : le portefeuille peut-il recevoir le credit ? ;</li>
 *   <li>debit des points (transaction locale, commitee) ;</li>
 *   <li>MS3 Paiement (OpenFeign) : versement du credit. Si Paiement REFUSE, les points sont rendus ;
 *       si Paiement ne repond pas, le resultat est inconnu et les points restent debites (jamais de double paiement).</li>
 * </ol>
 * Paiement n'ecoute pas l'evenement reward.redeemed : Fidelite verse donc le credit elle-meme
 * (fidelite.rules.redeem.credit-wallet-directly=true).
 */
@Service
@RequiredArgsConstructor
public class RedemptionService {
    private final LoyaltyService loyaltyService;
    private final PaiementAdapter paiement;
    private final FideliteRules rules;

    public PointTransaction redeem(String userId, UUID rewardId) {
        loyaltyService.assertCanRedeem(userId, rewardId);
        paiement.requireCreditableWallet(userId);
        PointTransaction t = loyaltyService.applyRedemption(userId, rewardId);
        if (rules.getRedeem().isCreditWalletDirectly()) {
            creditOrCompensate(userId, t);
        }
        return t;
    }

    private void creditOrCompensate(String userId, PointTransaction t) {
        String label = "Fidelite reward " + (t.getReward() != null ? t.getReward().getName() + " " : "") + "[" + t.getEventId() + "]";
        try {
            paiement.creditWallet(userId, t.getCreditAmountDT(), label);
        } catch (PaiementAdapter.CreditRefusedException e) {
            loyaltyService.revertRedemption(t.getId());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Le credit n'a pas pu etre verse, vos points n'ont pas ete debites. " + e.getMessage());
        }
    }
}