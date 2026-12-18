package tn.esprit.autoloc.incidents.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.incidents.entity.SosAlert;
import tn.esprit.autoloc.incidents.entity.SosStatus;
import tn.esprit.autoloc.incidents.service.SosAlertService;

import java.util.List;

@RestController
@RequestMapping("/sos")
public class SosController {

    private final SosAlertService service;

    public SosController(SosAlertService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SosAlert create(@Valid @RequestBody SosAlert alert) {
        return service.create(alert);
    }

    @GetMapping
    public List<SosAlert> findAll(@RequestParam(required = false) SosStatus status,
                                  @RequestParam(required = false) Long userId) {
        return service.findAll(status, userId);
    }

    @GetMapping("/{id}")
    public SosAlert findById(@PathVariable String id) {
        return service.findById(id);
    }

    @PutMapping("/{id}")
    public SosAlert update(@PathVariable String id, @Valid @RequestBody SosAlert alert) {
        return service.update(id, alert);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        service.delete(id);
    }
}