package tn.esprit.autoloc.avis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.avis.dto.RankedRideDto;
import tn.esprit.autoloc.avis.dto.RideReliabilityDto;
import tn.esprit.autoloc.avis.dto.RideReminderSummaryDto;
import tn.esprit.autoloc.avis.dto.RideReviewClosureDto;
import tn.esprit.autoloc.avis.service.RideInsightService;
import tn.esprit.autoloc.avis.service.RideReviewOrchestrationService;

import java.util.List;

@RestController
@RequestMapping("/rides")
@RequiredArgsConstructor
public class RideInsightController {

    private final RideInsightService rideInsightService;
    private final RideReviewOrchestrationService orchestrationService;

    // F2
    @GetMapping("/{rideId}/reliability")
    public RideReliabilityDto getReliability(@PathVariable String rideId) {
        return rideInsightService.getReliability(rideId);
    }

    // F3
    @GetMapping("/search")
    public List<RankedRideDto> search(@RequestParam String departure,
                                      @RequestParam String arrival,
                                      @RequestParam(defaultValue = "1") int seats,
                                      @RequestParam(required = false) Double minScore) {
        return rideInsightService.searchRanked(departure, arrival, seats, minScore);
    }

    // F3 (Action) : clôture d'évaluation d'un trajet terminé + notifications
    @PostMapping("/{rideId}/close-reviews")
    public RideReviewClosureDto closeReviews(@PathVariable String rideId) {
        return orchestrationService.closeReviewsForRide(rideId);
    }

    // F4 (Action) : relance et synchronisation des avis en attente d'un trajet
    @PostMapping("/{rideId}/remind-pending-reviews")
    public RideReminderSummaryDto remindPending(@PathVariable String rideId) {
        return orchestrationService.remindPendingForRide(rideId);
    }
}