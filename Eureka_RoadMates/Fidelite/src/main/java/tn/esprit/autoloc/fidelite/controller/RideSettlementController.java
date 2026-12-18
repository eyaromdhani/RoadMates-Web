package tn.esprit.autoloc.fidelite.controller;

import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.fidelite.dto.RideSettlementResult;
import tn.esprit.autoloc.fidelite.service.RideSettlementService;

@RestController
@RequestMapping("/api/loyalty/rides")
public class RideSettlementController {
    private final RideSettlementService service;

    public RideSettlementController(RideSettlementService service) {
        this.service = service;
    }

    // POST /api/loyalty/rides/{rideId}/settle
    // -> MS1 (Feign) valide le trajet termine, MS5 (Feign) donne le bonus de reputation,
    //    puis les points sont credites a tous les participants (idempotent).
    @PostMapping("/{rideId}/settle")
    public RideSettlementResult settle(@PathVariable String rideId) {
        return service.settle(rideId);
    }
}
