package tn.esprit.autoloc.avis.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.autoloc.avis.dto.DriverDashboardDto;
import tn.esprit.autoloc.avis.service.DriverDashboardService;

@RestController
@RequiredArgsConstructor
public class DriverDashboardController {

    private final DriverDashboardService dashboardService;

    @GetMapping("/drivers/{driverId}/dashboard")
    public DriverDashboardDto getDashboard(@PathVariable String driverId) {
        return dashboardService.getDashboard(driverId);
    }
}