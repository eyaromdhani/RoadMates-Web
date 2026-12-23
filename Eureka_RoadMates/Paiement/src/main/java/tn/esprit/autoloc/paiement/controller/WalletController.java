package tn.esprit.autoloc.paiement.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.paiement.dto.AmountRequest;
import tn.esprit.autoloc.paiement.dto.CreateWalletRequest;
import tn.esprit.autoloc.paiement.dto.RewardRedemptionResponse;
import tn.esprit.autoloc.paiement.dto.WalletResponse;
import tn.esprit.autoloc.paiement.service.PaymentSyncOrchestrationService;
import tn.esprit.autoloc.paiement.service.WalletService;
import java.util.UUID;

@RestController
@RequestMapping("/wallets")
@Tag(name = "Wallets", description = "Gestion du portefeuille virtuel RoadMates (TND) et conversion des recompenses fidelite")
public class WalletController {
    private final WalletService service;
    private final PaymentSyncOrchestrationService orchestrationService;

    public WalletController(WalletService service, PaymentSyncOrchestrationService orchestrationService) {
        this.service = service;
        this.orchestrationService = orchestrationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WalletResponse create(@Valid @RequestBody CreateWalletRequest request) {
        return WalletResponse.from(service.create(request));
    }

    @GetMapping("/me")
    public WalletResponse me(@RequestHeader("X-User-Id") String ownerId) {
        return WalletResponse.from(service.getByOwner(ownerId));
    }

    @PostMapping("/me/deposit")
    public WalletResponse deposit(@RequestHeader("X-User-Id") String ownerId,
                                  @Valid @RequestBody AmountRequest request) {
        return WalletResponse.from(service.deposit(ownerId, request));
    }

    /**
     * [Sync 1 MS : Paiement -> Fidelite]
     * Convertit une recompense fidelite en credit TND sur le portefeuille avec verification des points,
     * plafond mensuel anti-abus et idempotence.
     */
    @PostMapping("/me/redeem-reward/{rewardId}")
    @Operation(summary = "[Sync 1 MS : Fidelite] Convertir une recompense fidelite en credit portefeuille TND")
    public RewardRedemptionResponse redeemReward(@RequestHeader("X-User-Id") String ownerId,
                                                 @PathVariable UUID rewardId) {
        return orchestrationService.redeemRewardToWallet(ownerId, rewardId);
    }

    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestHeader("X-User-Id") String ownerId) {
        service.deleteEmptyWallet(ownerId);
    }
}
