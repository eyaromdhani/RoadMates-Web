package tn.esprit.autoloc.avis.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import tn.esprit.autoloc.avis.dto.ReviewRightRequestDto;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.service.ReviewRightService;

import java.util.List;

@RestController
@RequestMapping("/review-rights")
@RequiredArgsConstructor
@Validated
public class ReviewRightController {

    private final ReviewRightService reviewRightService;

    @PostMapping
    public ResponseEntity<ReviewRight> create(@Valid @RequestBody ReviewRightRequestDto right) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviewRightService.create(right.toEntity()));
    }

    // F1 : création des deux droits d'avis à partir d'une réservation terminée
    @PostMapping("/from-booking/{bookingId}")
    public ResponseEntity<List<ReviewRight>> createFromBooking(@PathVariable String bookingId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviewRightService.createFromBooking(bookingId));
    }

    @GetMapping
    public List<ReviewRight> getAll(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être positive") int page,
            @RequestParam(defaultValue = "50") @Min(value = 1, message = "La taille doit être au moins 1")
            @Max(value = 100, message = "La taille maximale est 100") int size) {
        return reviewRightService.getAll(page, size);
    }

    @GetMapping("/{id}")
    public ReviewRight getById(@PathVariable String id) {
        return reviewRightService.getById(id);
    }

    @GetMapping("/reviewer/{reviewerId}")
    public List<ReviewRight> getByReviewer(@PathVariable String reviewerId) {
        return reviewRightService.getByReviewer(reviewerId);
    }

    @GetMapping("/status/{status}")
    public List<ReviewRight> getByStatus(@PathVariable RightStatus status) {
        return reviewRightService.getByStatus(status);
    }

    @PutMapping("/{id}")
    public ReviewRight update(@PathVariable String id, @Valid @RequestBody ReviewRightRequestDto right) {
        return reviewRightService.update(id, right.toEntity());
    }

    @PatchMapping("/{id}/status")
    public ReviewRight updateStatus(@PathVariable String id, @RequestParam RightStatus status) {
        return reviewRightService.updateStatus(id, status);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        reviewRightService.delete(id);
        return ResponseEntity.noContent().build();
    }
}