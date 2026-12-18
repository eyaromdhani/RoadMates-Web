package tn.esprit.autoloc.fidelite.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.integration.adapter.PaiementAdapter;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedemptionServiceTest {

    @Mock LoyaltyService loyaltyService;
    @Mock PaiementAdapter paiement;
    @InjectMocks RedemptionService service;

    @Test
    void checksLocalRulesThenWalletThenDebits() {
        UUID rewardId = UUID.randomUUID();

        service.redeem("u1", rewardId);

        InOrder order = inOrder(loyaltyService, paiement);
        order.verify(loyaltyService).assertCanRedeem("u1", rewardId);
        order.verify(paiement).requireCreditableWallet("u1");
        order.verify(loyaltyService).applyRedemption("u1", rewardId);
    }

    @Test
    void neverDebitsPointsWhenWalletIsUnusable() {
        UUID rewardId = UUID.randomUUID();
        when(paiement.requireCreditableWallet("u1"))
                .thenThrow(new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "Paiement down"));

        assertThrows(BusinessException.class, () -> service.redeem("u1", rewardId));
        verify(loyaltyService, never()).applyRedemption(any(), any());
    }
}
