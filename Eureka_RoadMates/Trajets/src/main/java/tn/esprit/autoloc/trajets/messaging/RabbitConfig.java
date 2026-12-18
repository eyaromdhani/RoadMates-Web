package tn.esprit.autoloc.trajets.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "roadmates.events";
    public static final String BOOKING_QUEUE = "trajets.booking.queue";
    public static final String INCIDENT_QUEUE = "trajets.incident.queue";

    public static final String BOOKING_CONFIRMED = "booking.confirmed";
    public static final String BOOKING_CANCELLED = "booking.cancelled";
    public static final String INCIDENT_REPORTED = "incident.reported";
    public static final String INCIDENT_RESOLVED = "incident.resolved";

    public static final String RIDE_PUBLISHED = "ride.published";
    public static final String RIDE_CANCELLED = "ride.cancelled";
    public static final String RIDE_COMPLETED = "ride.completed";
    public static final String RIDE_SUSPENDED = "ride.suspended";
    public static final String RIDE_RESUMED = "ride.resumed";
    public static final String RIDE_UPDATED = "ride.updated";

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue bookingQueue() {
        return QueueBuilder.durable(BOOKING_QUEUE).build();
    }

    @Bean
    public Queue incidentQueue() {
        return QueueBuilder.durable(INCIDENT_QUEUE).build();
    }

    @Bean
    public Declarables bindings(TopicExchange eventsExchange, Queue bookingQueue, Queue incidentQueue) {
        return new Declarables(
                BindingBuilder.bind(bookingQueue).to(eventsExchange).with(BOOKING_CONFIRMED),
                BindingBuilder.bind(bookingQueue).to(eventsExchange).with(BOOKING_CANCELLED),
                BindingBuilder.bind(incidentQueue).to(eventsExchange).with(INCIDENT_REPORTED),
                BindingBuilder.bind(incidentQueue).to(eventsExchange).with(INCIDENT_RESOLVED));
    }

    /**
     * Conversion JSON. Le type est déduit du paramètre de la méthode @RabbitListener (INFERRED) :
     * ainsi les messages envoyés par les autres microservices (autres packages Java, ou Node.js)
     * sont lus sans dépendre de leur en-tête "__TypeId__".
     */
    @Bean
    public MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
