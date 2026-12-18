package tn.esprit.autoloc.fidelite.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.entity.PointTransaction;
import tn.esprit.autoloc.fidelite.integration.adapter.PaiementAdapter;

import java.util.UUID;

/**
 * Echange de points contre du credit Wallet. Orchestration en 3 temps :
 * <ol>
 *   <li>controles locaux (solde, recompense active, plafond de credit) - echec rapide ;</li>
 *   <li>MS3 Paiement (OpenFeign, synchrone) : le portefeuille peut-il recevoir le credit ? ;</li>
 *   <li>debit des points en transaction, puis RewardRedeemed publie sur RabbitMQ apres commit.</li>
 * </ol>
 * Les points ne sont donc jamais debites si le credit ne peut pas etre verse.
 */
@Service
@RequiredArgsConstructor
public class RedemptionService {
    private final LoyaltyService loyaltyService;
    private final PaiementAdapter paiement;

    public PointTransaction redeem(String userId, UUID rewardId) {
        loyaltyService.assertCanRedeem(userId, rewardId);
        paiement.requireCreditableWallet(userId);
        return loyaltyService.applyRedemption(userId, rewardId);
    }
}
