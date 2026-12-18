package tn.esprit.autoloc.avis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.avis.dto.RankedRideDto;
import tn.esprit.autoloc.avis.dto.RideReliabilityDto;
import tn.esprit.autoloc.avis.service.RideInsightService;

import java.util.List;

@RestController
@RequestMapping("/rides")
@RequiredArgsConstructor
public class RideInsightController {

    private final RideInsightService rideInsightService;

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
}