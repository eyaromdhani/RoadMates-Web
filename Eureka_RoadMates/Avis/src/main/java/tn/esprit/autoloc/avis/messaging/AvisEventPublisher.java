package tn.esprit.autoloc.avis.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.avis.entity.Review;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.TrustScore;
import tn.esprit.autoloc.avis.messaging.event.ReputationLowEvent;
import tn.esprit.autoloc.avis.messaging.event.ReviewCreatedEvent;
import tn.esprit.autoloc.avis.messaging.event.ReviewReminderEvent;
import tn.esprit.autoloc.avis.messaging.event.TrustScoreUpdatedEvent;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static tn.esprit.autoloc.avis.messaging.MessagingConstants.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class AvisEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @org.springframework.beans.factory.annotation.Value("${reviews.messaging.publisher.confirm-timeout-ms:3000}")
    private long confirmTimeoutMillis;

    public boolean publishReviewCreated(Review review) {
        return send(RK_REVIEW_CREATED, new ReviewCreatedEvent(
                newId(), review.getId(), review.getRideId(), review.getReviewerId(),
                review.getRevieweeId(), review.getRating(), now(), EVENT_VERSION));
    }

    public boolean publishTrustScoreUpdated(TrustScore ts, String level) {
        return send(RK_TRUSTSCORE_UPDATED, new TrustScoreUpdatedEvent(
                newId(), ts.getUserId(), ts.getScore(), ts.getAverageRating(),
                ts.getReviewCount(), level, now(), EVENT_VERSION));
    }

    public boolean publishReputationLow(TrustScore ts) {
        return send(RK_REPUTATION_LOW, new ReputationLowEvent(
                newId(), ts.getUserId(), ts.getScore(), ts.getReviewCount(), now(), EVENT_VERSION));
    }

    public boolean publishReviewReminder(ReviewRight right) {
        return send(RK_REVIEW_REMINDER, new ReviewReminderEvent(
                newId(), right.getId(), right.getBookingId(), right.getRideId(),
                right.getReviewerId(), right.getExpiresAt().toInstant().toString(), EVENT_VERSION));
    }

    private boolean send(String routingKey, Object payload) {
        CorrelationData correlationData = new CorrelationData(newId());
        try {
            rabbitTemplate.convertAndSend(AVIS_EXCHANGE, routingKey, payload, correlationData);
            CorrelationData.Confirm confirm = correlationData.getFuture()
                    .get(confirmTimeoutMillis, TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) {
                throw new AmqpException("RabbitMQ a rejeté la publication : " + confirm.getReason());
            }

            ReturnedMessage returned = correlationData.getReturned();
            if (returned != null) {
                throw new AmqpException("Aucune file n'a accepté " + routingKey
                        + " : " + returned.getReplyText());
            }

            log.info("Événement confirmé par RabbitMQ : {} (correlationId={})",
                    routingKey, correlationData.getId());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Attente de confirmation RabbitMQ interrompue pour {} : {}", routingKey, e.getMessage());
            return false;
        } catch (ExecutionException | TimeoutException | AmqpException e) {
            log.warn("Publication de {} non confirmée par RabbitMQ : {}", routingKey, e.getMessage());
            return false;
        }
    }

    private String newId() {
        return UUID.randomUUID().toString();
    }

    private String now() {
        return Instant.now().toString();
    }
}