package tn.esprit.autoloc.trajets.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.trajets.dto.CancellationReport;
import tn.esprit.autoloc.trajets.dto.CompletionReport;
import tn.esprit.autoloc.trajets.entity.Ride;
import tn.esprit.autoloc.trajets.service.RideService;
import tn.esprit.autoloc.trajets.service.RideWorkflowService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/rides")
@RequiredArgsConstructor
public class RideController {

    private final RideService service;
    private final RideWorkflowService workflow;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Ride create(@RequestHeader(value = "X-User-Id", required = false) UUID userId,
                       @RequestBody Ride ride) {
        return workflow.publish(ride, userId);
    }

    // GET /api/rides  ou  GET /api/rides?from=Tunis&to=Sfax
    @GetMapping
    public List<Ride> search(@RequestParam(required = false) String from,
                             @RequestParam(required = false) String to) {
        return service.search(from, to);
    }

    @GetMapping("/{id}")
    public Ride one(@PathVariable Long id) {
        return service.findById(id);
    }

    @GetMapping("/driver/{driverId}")
    public List<Ride> byDriver(@PathVariable UUID driverId) {
        return service.findByDriver(driverId);
    }

    @PutMapping("/{id}")
    public Ride update(@PathVariable Long id,
                       @RequestHeader(value = "X-User-Id", required = false) UUID userId,
                       @RequestBody Ride ride) {
        return workflow.modify(id, ride, userId);
    }

    // S2 : annuler avec politique de pénalité (Reservation) puis ride.cancelled
    @PostMapping("/{id}/cancel")
    public CancellationReport cancel(@PathVariable Long id,
                                     @RequestHeader(value = "X-User-Id", required = false) UUID userId,
                                     @RequestBody(required = false) Map<String, String> body) {
        return workflow.cancel(id, body == null ? null : body.get("reason"), userId);
    }

    // M2 : démarrer (Reservation + Incidents)
    @PostMapping("/{id}/start")
    public Ride start(@PathVariable Long id,
                      @RequestHeader(value = "X-User-Id", required = false) UUID userId) {
        return workflow.start(id, userId);
    }

    // terminer : bilan + ride.completed
    @PostMapping("/{id}/complete")
    public CompletionReport complete(@PathVariable Long id,
                                     @RequestHeader(value = "X-User-Id", required = false) UUID userId) {
        return workflow.complete(id, userId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}