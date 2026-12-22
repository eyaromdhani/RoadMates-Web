package tn.esprit.autoloc.fidelite.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tn.esprit.autoloc.fidelite.config.FideliteRules;
import tn.esprit.autoloc.fidelite.entity.PointTransaction;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.adapter.PaiementAdapter;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedemptionServiceTest {

    @Mock LoyaltyService loyaltyService;
    @Mock PaiementAdapter paiement;
    @Spy FideliteRules rules = new FideliteRules();
    @InjectMocks RedemptionService service;

    private static PointTransaction tx() {
        PointTransaction t = new PointTransaction();
        t.setId(UUID.randomUUID());
        t.setEventId(UUID.randomUUID());
        t.setCreditAmountDT(new BigDecimal("10"));
        return t;
    }

    @Test
    void checksLocalRulesThenWalletThenDebitsThenCredits() {
        UUID rewardId = UUID.randomUUID();
        when(loyaltyService.applyRedemption("u1", rewardId)).thenReturn(tx());

        service.redeem("u1", rewardId);

        InOrder order = inOrder(loyaltyService, paiement);
        order.verify(loyaltyService).assertCanRedeem("u1", rewardId);
        order.verify(paiement).requireCreditableWallet("u1");
        order.verify(loyaltyService).applyRedemption("u1", rewardId);
        order.verify(paiement).creditWallet(eq("u1"), eq(new BigDecimal("10")), anyString());
    }

    @Test
    void neverDebitsPointsWhenWalletIsUnusable() {
        UUID rewardId = UUID.randomUUID();
        when(paiement.requireCreditableWallet("u1"))
                .thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Paiement down"));

        assertThrows(BusinessException.class, () -> service.redeem("u1", rewardId));
        verify(loyaltyService, never()).applyRedemption(any(), any());
    }

    @Test
    void givesPointsBackWhenPaiementRefusesTheCredit() {
        UUID rewardId = UUID.randomUUID();
        PointTransaction t = tx();
        when(loyaltyService.applyRedemption("u1", rewardId)).thenReturn(t);
        doThrow(new PaiementAdapter.CreditRefusedException(HttpStatus.SERVICE_UNAVAILABLE, "HTTP 500"))
                .when(paiement).creditWallet(any(), any(), any());

        assertThrows(BusinessException.class, () -> service.redeem("u1", rewardId));
        verify(loyaltyService).revertRedemption(t.getId());
    }

    @Test
    void keepsThePointsDebitedWhenTheCreditOutcomeIsUnknown() {
        UUID rewardId = UUID.randomUUID();
        when(loyaltyService.applyRedemption("u1", rewardId)).thenReturn(tx());
        doThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "timeout"))
                .when(paiement).creditWallet(any(), any(), any());

        assertThrows(BusinessException.class, () -> service.redeem("u1", rewardId));
        verify(loyaltyService, never()).revertRedemption(any());
    }

    @Test
    void doesNotCreditDirectlyWhenTheFlagIsOff() {
        UUID rewardId = UUID.randomUUID();
        rules.getRedeem().setCreditWalletDirectly(false);
        when(loyaltyService.applyRedemption("u1", rewardId)).thenReturn(tx());

        service.redeem("u1", rewardId);

        verify(paiement, never()).creditWallet(any(), any(), any());
    }
}