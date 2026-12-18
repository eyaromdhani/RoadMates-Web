package tn.esprit.autoloc.incidents.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.incidents.entity.IncidentConfirmation;
import tn.esprit.autoloc.incidents.service.IncidentConfirmationService;

import java.util.List;

@RestController
@RequestMapping("/confirmations")
public class IncidentConfirmationController {

    private final IncidentConfirmationService service;

    public IncidentConfirmationController(IncidentConfirmationService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentConfirmation create(@Valid @RequestBody IncidentConfirmation confirmation) {
        return service.create(confirmation);
    }

    @GetMapping
    public List<IncidentConfirmation> findAll(@RequestParam(required = false) String incidentId) {
        return service.findAll(incidentId);
    }

    @GetMapping("/{id}")
    public IncidentConfirmation findById(@PathVariable String id) {
        return service.findById(id);
    }

    @PutMapping("/{id}")
    public IncidentConfirmation update(@PathVariable String id,
                                       @Valid @RequestBody IncidentConfirmation confirmation) {
        return service.update(id, confirmation);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}