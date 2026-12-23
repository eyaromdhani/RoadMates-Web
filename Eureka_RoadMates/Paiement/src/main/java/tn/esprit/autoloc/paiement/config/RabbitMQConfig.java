package tn.esprit.autoloc.paiement.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // Exchange principal conforme au diagramme d'architecture RoadMates
    public static final String ROADMATES_EXCHANGE = "roadmates.events";

    // Dead-letter exchange & queue pour les messages en echec apres retries
    public static final String DLX_EXCHANGE = "roadmates.dlx";
    public static final String PAIEMENT_DLQ = "paiement.dlq";
    public static final String DLQ_ROUTING_KEY = "paiement.dead-letter";

    // Queues entrantes consommees par Paiement (3 fonctionnalites asynchrones)
    public static final String BOOKING_CONFIRMED_QUEUE = "paiement.booking.confirmed.queue";
    public static final String BOOKING_CANCELLED_QUEUE = "paiement.booking.cancelled.queue";
    public static final String RIDE_COMPLETED_QUEUE = "paiement.ride.completed.queue";
    public static final String REWARD_REDEEMED_QUEUE = "paiement.reward.redeemed.queue";

    // Routing keys entrantes
    public static final String RK_BOOKING_CONFIRMED = "booking.confirmed";
    public static final String RK_BOOKING_CANCELLED = "booking.cancelled";
    public static final String RK_RIDE_COMPLETED = "ride.completed";
    public static final String RK_REWARD_REDEEMED = "reward.redeemed";

    // Queues sortantes publiees par Paiement (durables pour mise en file meme si les consommateurs sont arretes)
    public static final String PAYMENT_SUCCEEDED_QUEUE = "payment.succeeded.queue";
    public static final String PAYMENT_FAILED_QUEUE = "payment.failed.queue";
    public static final String PAYOUT_RELEASED_QUEUE = "payment.payout.released.queue";
    public static final String PAYMENT_NOTIFICATION_QUEUE = "paymentNotificationQueue";

    // Routing keys sortantes
    public static final String RK_PAYMENT_SUCCEEDED = "payment.succeeded";
    public static final String RK_PAYMENT_FAILED = "payment.failed";
    public static final String RK_PAYOUT_RELEASED = "payment.payout.released";
    public static final String RK_PAYMENT_NOTIFICATION = "payment.notification";

    @Bean
    public TopicExchange roadmatesExchange() {
        return new TopicExchange(ROADMATES_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE, true, false);
    }

    @Bean
    public Queue paiementDeadLetterQueue() {
        return QueueBuilder.durable(PAIEMENT_DLQ).build();
    }

    @Bean
    public Binding paiementDlqBinding(Queue paiementDeadLetterQueue, DirectExchange deadLetterExchange) {
        return BindingBuilder.bind(paiementDeadLetterQueue).to(deadLetterExchange).with(DLQ_ROUTING_KEY);
    }

    // --- Inbound Queues (consumed by Paiement) ---

    @Bean
    public Queue bookingConfirmedQueue() {
        return durableWithDlx(BOOKING_CONFIRMED_QUEUE);
    }

    @Bean
    public Binding bookingConfirmedBinding(Queue bookingConfirmedQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(bookingConfirmedQueue).to(roadmatesExchange).with(RK_BOOKING_CONFIRMED);
    }

    @Bean
    public Queue bookingCancelledQueue() {
        return durableWithDlx(BOOKING_CANCELLED_QUEUE);
    }

    @Bean
    public Binding bookingCancelledBinding(Queue bookingCancelledQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(bookingCancelledQueue).to(roadmatesExchange).with(RK_BOOKING_CANCELLED);
    }

    @Bean
    public Queue rideCompletedQueue() {
        return durableWithDlx(RIDE_COMPLETED_QUEUE);
    }

    @Bean
    public Binding rideCompletedBinding(Queue rideCompletedQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(rideCompletedQueue).to(roadmatesExchange).with(RK_RIDE_COMPLETED);
    }

    @Bean
    public Queue rewardRedeemedQueue() {
        return durableWithDlx(REWARD_REDEEMED_QUEUE);
    }

    @Bean
    public Binding rewardRedeemedBinding(Queue rewardRedeemedQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(rewardRedeemedQueue).to(roadmatesExchange).with(RK_REWARD_REDEEMED);
    }

    // --- Outbound Queues (published by Paiement) ---

    @Bean
    public Queue paymentSucceededQueue() {
        return QueueBuilder.durable(PAYMENT_SUCCEEDED_QUEUE).build();
    }

    @Bean
    public Binding paymentSucceededBinding(Queue paymentSucceededQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(paymentSucceededQueue).to(roadmatesExchange).with(RK_PAYMENT_SUCCEEDED);
    }

    @Bean
    public Queue paymentFailedQueue() {
        return QueueBuilder.durable(PAYMENT_FAILED_QUEUE).build();
    }

    @Bean
    public Binding paymentFailedBinding(Queue paymentFailedQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(paymentFailedQueue).to(roadmatesExchange).with(RK_PAYMENT_FAILED);
    }

    @Bean
    public Queue payoutReleasedQueue() {
        return QueueBuilder.durable(PAYOUT_RELEASED_QUEUE).build();
    }

    @Bean
    public Binding payoutReleasedBinding(Queue payoutReleasedQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(payoutReleasedQueue).to(roadmatesExchange).with(RK_PAYOUT_RELEASED);
    }

    /** Queue texte simple conforme a l'atelier RabbitMQ (ex. jobQueue). */
    @Bean
    public Queue paymentNotificationQueue() {
        return new Queue(PAYMENT_NOTIFICATION_QUEUE, true);
    }

    @Bean
    public Binding paymentNotificationBinding(Queue paymentNotificationQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(paymentNotificationQueue).to(roadmatesExchange).with(RK_PAYMENT_NOTIFICATION);
    }

    @Bean
    public MessageConverter jackson2JsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        return template;
    }

    private Queue durableWithDlx(String name) {
        return QueueBuilder.durable(name)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLQ_ROUTING_KEY)
                .build();
    }
}
