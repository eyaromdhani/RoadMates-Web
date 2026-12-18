package tn.esprit.autoloc.avis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.autoloc.avis.service.ReviewRightMaintenanceService;

import java.util.Map;

@RestController
@RequestMapping("/review-rights/maintenance")
@RequiredArgsConstructor
public class ReviewRightMaintenanceController {

    private final ReviewRightMaintenanceService maintenanceService;

    @PostMapping("/run")
    public Map<String, Integer> run() {
        return maintenanceService.run();
    }
}