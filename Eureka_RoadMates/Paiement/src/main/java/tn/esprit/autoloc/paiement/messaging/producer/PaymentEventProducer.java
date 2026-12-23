package tn.esprit.autoloc.paiement.messaging.producer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.paiement.config.RabbitMQConfig;
import tn.esprit.autoloc.paiement.messaging.event.*;

@Service
public class PaymentEventProducer {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventProducer.class);
    private final RabbitTemplate rabbitTemplate;

    public PaymentEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    /**
     * Publication d'une notification texte simple conforme a l'atelier RabbitMQ
     * (equivalente a JobProducer.envoyerNotification vers la queue durable).
     */
    public void envoyerNotification(String message) {
        try {
            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.ROADMATES_EXCHANGE,
                    RabbitMQConfig.RK_PAYMENT_NOTIFICATION,
                    message
            );
            System.out.println("Notification envoyee a RabbitMQ : " + message);
            log.info("Published payment notification to RabbitMQ: {}", message);
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible lors de l'envoi de la notification texte ({}): {}",
                    message, ex.getMessage());
        }
    }

    public void publishPaymentSucceeded(PaymentOutcomeEvent event) {
        sendBestEffort(RabbitMQConfig.RK_PAYMENT_SUCCEEDED, event);
        envoyerNotification("Paiement confirme (" + event.amount() + " TND) pour la reservation #"
                + event.bookingId() + " - passager " + event.payerId());
    }

    public void publishPaymentFailed(PaymentOutcomeEvent event) {
        sendBestEffort(RabbitMQConfig.RK_PAYMENT_FAILED, event);
        envoyerNotification("Echec de paiement (" + event.amount() + " TND) pour la reservation #"
                + event.bookingId() + " : " + event.reason());
    }

    public void publishPayoutReleased(PayoutReleasedEvent event) {
        sendBestEffort(RabbitMQConfig.RK_PAYOUT_RELEASED, event);
        envoyerNotification("Versement conducteur libere pour le trajet #" + event.rideId()
                + " : " + event.totalNetPayout() + " TND credites a " + event.driverId()
                + " (commission " + event.totalPlatformFee() + " TND)");
    }

    // --- Publication stricte utilisee par le controleur d'evenements asynchrones ---

    public void publishBookingConfirmed(BookingConfirmedEvent event) {
        sendStrict(RabbitMQConfig.RK_BOOKING_CONFIRMED, event);
    }

    public void publishBookingCancelled(BookingCancelledEvent event) {
        sendStrict(RabbitMQConfig.RK_BOOKING_CANCELLED, event);
    }

    public void publishRideCompleted(RideCompletedEvent event) {
        sendStrict(RabbitMQConfig.RK_RIDE_COMPLETED, event);
    }

    public void publishRewardRedeemed(RewardRedeemedEvent event) {
        sendStrict(RabbitMQConfig.RK_REWARD_REDEEMED, event);
    }

    private void sendBestEffort(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.ROADMATES_EXCHANGE, routingKey, payload);
            log.info("Published event on exchange '{}' with routingKey '{}': {}",
                    RabbitMQConfig.ROADMATES_EXCHANGE, routingKey, payload);
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible lors de la publication sur '{}': {}", routingKey, ex.getMessage());
        }
    }

    private void sendStrict(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.ROADMATES_EXCHANGE, routingKey, payload);
            System.out.println("Evenement envoye a RabbitMQ [" + routingKey + "] : " + payload);
            log.info("Published strict event on exchange '{}' with routingKey '{}'",
                    RabbitMQConfig.ROADMATES_EXCHANGE, routingKey);
        } catch (AmqpException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Impossible de publier sur RabbitMQ (" + routingKey + ") : broker inaccessible sur localhost:5672",
                    ex
            );
        }
    }
}
