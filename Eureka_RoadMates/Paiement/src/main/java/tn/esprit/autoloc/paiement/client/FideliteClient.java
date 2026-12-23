package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.paiement.client.dto.LoyaltyAccountDto;
import tn.esprit.autoloc.paiement.client.dto.PointTransactionDto;
import tn.esprit.autoloc.paiement.client.dto.RewardDto;
import java.util.UUID;

@FeignClient(name = "fidelite")
public interface FideliteClient {

    @GetMapping("/api/loyalty/accounts/user/{userId}")
    LoyaltyAccountDto getAccountByUser(@PathVariable("userId") String userId);

    @GetMapping("/api/loyalty/rewards/{id}")
    RewardDto getReward(@PathVariable("id") UUID rewardId);

    @PostMapping("/api/loyalty/accounts/redeem")
    PointTransactionDto redeemReward(@RequestParam("userId") String userId,
                                     @RequestParam("rewardId") UUID rewardId);
}
