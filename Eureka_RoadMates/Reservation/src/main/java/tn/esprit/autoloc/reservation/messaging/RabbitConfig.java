package tn.esprit.autoloc.reservation.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitConfig.class);

    // Exchange commun à tous les microservices
    public static final String EXCHANGE = "roadmates.events";
    // File d'audit : garde une copie de tous les événements de réservation
    public static final String AUDIT_QUEUE = "reservation.booking-events.audit";
    public static final String RIDE_EVENTS_QUEUE = "reservation.ride-events";
    public static final String RIDE_EVENTS_DLQ = "reservation.ride-events.dlq";

    @Bean
    public TopicExchange roadmatesExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue bookingAuditQueue() {
        return QueueBuilder.durable(AUDIT_QUEUE).build();
    }

    @Bean
    public Binding bookingAuditBinding(Queue bookingAuditQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(bookingAuditQueue).to(roadmatesExchange).with("booking.#");
    }

    // Messages en JSON (dates au format ISO grâce à l'ObjectMapper de Spring Boot)
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    // Crée l'exchange, la file et la liaison dès le démarrage (sinon seulement au 1er message)
    @Bean
    public ApplicationRunner declareRabbitObjects(AmqpAdmin amqpAdmin) {
        return args -> {
            try {
                if (amqpAdmin instanceof RabbitAdmin rabbitAdmin) {
                    rabbitAdmin.initialize();
                }
            } catch (Exception e) {
                log.warn("RabbitMQ indisponible au démarrage : {}", e.getMessage());
            }
        };
    }

    // File des événements de Trajets ; en cas d'échec définitif -> DLQ
    @Bean
    public Queue rideEventsQueue() {
        return QueueBuilder.durable(RIDE_EVENTS_QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(RIDE_EVENTS_DLQ)
                .build();
    }

    @Bean
    public Queue rideEventsDlq() {
        return QueueBuilder.durable(RIDE_EVENTS_DLQ).build();
    }

    @Bean
    public Binding rideCancelledBinding(Queue rideEventsQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(rideEventsQueue).to(roadmatesExchange).with("ride.cancelled");
    }

    @Bean
    public Binding rideUpdatedBinding(Queue rideEventsQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(rideEventsQueue).to(roadmatesExchange).with("ride.updated");
    }

    // A3 : fin de trajet publiée par Trajets
    @Bean
    public Binding rideCompletedBinding(Queue rideEventsQueue, TopicExchange roadmatesExchange) {
        return BindingBuilder.bind(rideEventsQueue).to(roadmatesExchange).with("ride.completed");
    }

}