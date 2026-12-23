package tn.esprit.autoloc.paiement.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.esprit.autoloc.paiement.config.RabbitMQConfig;
import tn.esprit.autoloc.paiement.dto.EventPublishedResponse;
import tn.esprit.autoloc.paiement.entity.ProcessedEvent;
import tn.esprit.autoloc.paiement.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.paiement.messaging.event.BookingConfirmedEvent;
import tn.esprit.autoloc.paiement.messaging.event.RewardRedeemedEvent;
import tn.esprit.autoloc.paiement.messaging.event.RideCompletedEvent;
import tn.esprit.autoloc.paiement.messaging.producer.PaymentEventProducer;
import tn.esprit.autoloc.paiement.repository.ProcessedEventRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Endpoints REST utilitaires permettant de publier les evenements metier dans RabbitMQ
 * (exchange roadmates.events) pour tester facilement les 3 flux asynchrones depuis Swagger / Postman,
 * et de consulter le journal d'idempotence (processed_events).
 */
@RestController
@RequestMapping("/payments/events")
@Tag(name = "Async Events (RabbitMQ)", description = "Publication et suivi des 3 fonctionnalites asynchrones RabbitMQ de MS3 Paiement")
public class PaymentAsyncEventsController {

    private final PaymentEventProducer producer;
    private final ProcessedEventRepository processedEvents;

    public PaymentAsyncEventsController(PaymentEventProducer producer,
                                        ProcessedEventRepository processedEvents) {
        this.producer = producer;
        this.processedEvents = processedEvents;
    }

    @PostMapping("/booking-confirmed")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "[Async 1a] Publier BookingConfirmed dans RabbitMQ (declenche escrow HELD + PaymentSucceeded/Failed)")
    public EventPublishedResponse publishBookingConfirmed(@Valid @RequestBody BookingConfirmedEvent request) {
        String eventId = resolveId(request.eventId());
        BookingConfirmedEvent enriched = new BookingConfirmedEvent(
                eventId, request.bookingId(), request.rideId(), request.passengerId(),
                request.driverId(), request.amount(), request.description());
        producer.publishBookingConfirmed(enriched);
        return new EventPublishedResponse(
                eventId,
                RabbitMQConfig.ROADMATES_EXCHANGE,
                RabbitMQConfig.RK_BOOKING_CONFIRMED,
                RabbitMQConfig.BOOKING_CONFIRMED_QUEUE,
                "PUBLISHED_TO_RABBITMQ",
                Instant.now()
        );
    }

    @PostMapping("/booking-cancelled")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "[Async 1b] Publier BookingCancelled dans RabbitMQ (declenche remboursement progressif)")
    public EventPublishedResponse publishBookingCancelled(@Valid @RequestBody BookingCancelledEvent request) {
        String eventId = resolveId(request.eventId());
        BookingCancelledEvent enriched = new BookingCancelledEvent(
                eventId, request.bookingId(), request.cancelledByDriver(),
                request.hoursBeforeDeparture(), request.reason());
        producer.publishBookingCancelled(enriched);
        return new EventPublishedResponse(
                eventId,
                RabbitMQConfig.ROADMATES_EXCHANGE,
                RabbitMQConfig.RK_BOOKING_CANCELLED,
                RabbitMQConfig.BOOKING_CANCELLED_QUEUE,
                "PUBLISHED_TO_RABBITMQ",
                Instant.now()
        );
    }

    @PostMapping("/ride-completed")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "[Async 2] Publier RideCompleted dans RabbitMQ (declenche reglement & versement conducteur)")
    public EventPublishedResponse publishRideCompleted(@Valid @RequestBody RideCompletedEvent request) {
        String eventId = resolveId(request.eventId());
        RideCompletedEvent enriched = new RideCompletedEvent(
                eventId, request.rideId(), request.driverId(), request.fromCity(),
                request.toCity(), request.driverTrustScore(), request.driverReviewCount(),
                request.hasActiveHighIncident());
        producer.publishRideCompleted(enriched);
        return new EventPublishedResponse(
                eventId,
                RabbitMQConfig.ROADMATES_EXCHANGE,
                RabbitMQConfig.RK_RIDE_COMPLETED,
                RabbitMQConfig.RIDE_COMPLETED_QUEUE,
                "PUBLISHED_TO_RABBITMQ",
                Instant.now()
        );
    }

    @PostMapping("/reward-redeemed")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "[Async 3] Publier RewardRedeemed dans RabbitMQ (declenche credit portefeuille REWARD_CREDIT)")
    public EventPublishedResponse publishRewardRedeemed(@Valid @RequestBody RewardRedeemedEvent request) {
        String eventId = resolveId(request.eventId());
        RewardRedeemedEvent enriched = new RewardRedeemedEvent(
                eventId, request.userId(), request.rewardId(), request.rewardName(),
                request.pointsSpent(), request.creditAmountDT());
        producer.publishRewardRedeemed(enriched);
        return new EventPublishedResponse(
                eventId,
                RabbitMQConfig.ROADMATES_EXCHANGE,
                RabbitMQConfig.RK_REWARD_REDEEMED,
                RabbitMQConfig.REWARD_REDEEMED_QUEUE,
                "PUBLISHED_TO_RABBITMQ",
                Instant.now()
        );
    }

    @GetMapping("/processed")
    @Operation(summary = "Consulter l'historique d'idempotence des evenements asynchrones traites")
    public List<ProcessedEvent> listProcessedEvents() {
        return processedEvents.findAllByOrderByProcessedAtDesc();
    }

    private String resolveId(String eventId) {
        return (eventId != null && !eventId.isBlank()) ? eventId.trim() : UUID.randomUUID().toString();
    }
}
