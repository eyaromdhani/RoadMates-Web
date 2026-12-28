package tn.esprit.autoloc.avis.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.validation.annotation.Validated;
import tn.esprit.autoloc.avis.dto.ReviewReportDto;
import tn.esprit.autoloc.avis.dto.ReviewRequestDto;
import tn.esprit.autoloc.avis.dto.ReviewUpdateDto;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.service.ReviewModerationService;
import tn.esprit.autoloc.avis.service.ReviewService;

import java.util.List;

@RestController
@RequestMapping("/reviews")
@RequiredArgsConstructor
@Validated
public class ReviewController {

    private final ReviewService reviewService;
    private final ReviewModerationService moderationService;

    @PostMapping
    public ResponseEntity<Review> create(@Valid @RequestBody ReviewRequestDto review) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.create(review.toEntity()));
    }

    @GetMapping
    public List<Review> getAll(
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "La page doit être positive") int page,
            @RequestParam(defaultValue = "50") @Min(value = 1, message = "La taille doit être au moins 1")
            @Max(value = 100, message = "La taille maximale est 100") int size) {
        return reviewService.getAll(page, size);
    }

    @GetMapping("/{id}")
    public Review getById(@PathVariable String id) {
        return reviewService.getById(id);
    }

    @GetMapping("/reviewee/{revieweeId}")
    public List<Review> getByReviewee(@PathVariable String revieweeId) {
        return reviewService.getByReviewee(revieweeId);
    }

    @GetMapping("/reviewer/{reviewerId}")
    public List<Review> getByReviewer(@PathVariable String reviewerId) {
        return reviewService.getByReviewer(reviewerId);
    }

    @GetMapping("/ride/{rideId}")
    public List<Review> getByRide(@PathVariable String rideId) {
        return reviewService.getByRide(rideId);
    }

    @PutMapping("/{id}")
    public Review update(@PathVariable String id, @Valid @RequestBody ReviewUpdateDto review) {
        return reviewService.update(id, review.toEntity());
    }

    @GetMapping("/reported")
    public List<Review> getReported() {
        return moderationService.getReported();
    }

    @PostMapping("/{id}/report")
    public Review report(@PathVariable String id,
                         @RequestHeader(value = "X-User-Id", required = false) String userId,
                         @Valid @RequestBody ReviewReportDto body) {
        return moderationService.report(id, userId, body.getReason());
    }

    @PostMapping("/{id}/resolve-report")
    public Review resolveReport(@PathVariable String id, @RequestParam boolean approve) {
        return moderationService.resolveReport(id, approve);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        reviewService.delete(id);
        return ResponseEntity.noContent().build();
    }
}