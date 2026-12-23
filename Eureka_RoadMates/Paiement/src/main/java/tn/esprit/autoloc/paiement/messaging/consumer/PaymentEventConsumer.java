package tn.esprit.autoloc.paiement.messaging.consumer;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.paiement.config.RabbitMQConfig;
import tn.esprit.autoloc.paiement.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.paiement.messaging.event.BookingConfirmedEvent;
import tn.esprit.autoloc.paiement.messaging.event.RewardRedeemedEvent;
import tn.esprit.autoloc.paiement.messaging.event.RideCompletedEvent;
import tn.esprit.autoloc.paiement.service.PaymentAsyncEventProcessor;

/**
 * Consumers RabbitMQ de MS3 Paiement (conforme a l'atelier RabbitMQ + architecture RoadMates).
 * Ecoute les files durables pour executer de maniere asynchrone et idempotente les 3 flux metiers :
 *  1) BookingConfirmed / BookingCancelled (Saga escrow & remboursement)
 *  2) RideCompleted (Reglement de fin de trajet & versement conducteur)
 *  3) RewardRedeemed (Credit portefeuille depuis les recompenses fidelite)
 */
@Service
public class PaymentEventConsumer {

    private final PaymentAsyncEventProcessor processor;

    public PaymentEventConsumer(PaymentAsyncEventProcessor processor) {
        this.processor = processor;
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CONFIRMED_QUEUE)
    public void onBookingConfirmed(BookingConfirmedEvent event) {
        printNotificationBanner("BOOKING_CONFIRMED",
                "Reservation #" + event.bookingId() + " | Passager " + event.passengerId()
                        + " | Montant " + event.amount() + " TND");
        processor.processBookingConfirmed(event);
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CANCELLED_QUEUE)
    public void onBookingCancelled(BookingCancelledEvent event) {
        printNotificationBanner("BOOKING_CANCELLED",
                "Annulation reservation #" + event.bookingId()
                        + " | Conducteur=" + event.cancelledByDriver()
                        + " | Heures avant depart=" + event.hoursBeforeDeparture());
        processor.processBookingCancelled(event);
    }

    @RabbitListener(queues = RabbitMQConfig.RIDE_COMPLETED_QUEUE)
    public void onRideCompleted(RideCompletedEvent event) {
        printNotificationBanner("RIDE_COMPLETED",
                "Fin du trajet #" + event.rideId() + " | Conducteur " + event.driverId()
                        + " | " + event.fromCity() + " -> " + event.toCity());
        processor.processRideCompleted(event);
    }

    @RabbitListener(queues = RabbitMQConfig.REWARD_REDEEMED_QUEUE)
    public void onRewardRedeemed(RewardRedeemedEvent event) {
        printNotificationBanner("REWARD_REDEEMED",
                "Credit fidelite +" + event.creditAmountDT() + " TND pour " + event.userId()
                        + " (" + event.rewardName() + ", " + event.pointsSpent() + " pts)");
        processor.processRewardRedeemed(event);
    }

    private void printNotificationBanner(String eventType, String details) {
        System.out.println("===========================");
        System.out.println("    NOUVELLE NOTIFICATION   ");
        System.out.println("===========================");
        System.out.println("[" + eventType + "] " + details);
        System.out.println("===========================");
    }
}
