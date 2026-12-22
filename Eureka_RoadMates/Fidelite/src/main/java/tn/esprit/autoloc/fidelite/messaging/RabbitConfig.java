package tn.esprit.autoloc.fidelite.messaging;

import org.springframework.amqp.core.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.autoloc.fidelite.config.MessagingProperties;

/**
 * Topologie : exchange topic partage "roadmates.events".
 * Fidelite possede 4 queues d'entree (chacune avec sa dead-letter queue) et publie sur le meme exchange.
 * Avis publie sur son propre exchange topic "avis.events" : la queue des avis y est aussi liee.
 */
@Configuration
public class RabbitConfig {

    public static final String BOOKING_CONFIRMED_QUEUE = "fidelite.booking-confirmed";
    public static final String REVIEW_SUBMITTED_QUEUE = "fidelite.review-submitted";
    public static final String RIDE_COMPLETED_QUEUE = "fidelite.ride-completed";
    public static final String BOOKING_CANCELLED_QUEUE = "fidelite.booking-cancelled";
    public static final String DEAD_LETTER_EXCHANGE = "fidelite.dlx";
    private static final String DLQ_SUFFIX = ".dlq";

    @Bean
    public TopicExchange eventsExchange(MessagingProperties props) {
        return new TopicExchange(props.getExchange(), true, false);
    }

    /** Meme definition que celle d'Avis (topic, durable) : la declarer des deux cotes est sans risque. */
    @Bean
    public TopicExchange avisExchange(MessagingProperties props) {
        return new TopicExchange(props.getAvisExchange(), true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Declarables fideliteTopology(@Qualifier("eventsExchange") TopicExchange eventsExchange,
                                        @Qualifier("avisExchange") TopicExchange avisExchange,
                                        DirectExchange deadLetterExchange,
                                        MessagingProperties props) {
        Queue booking = inputQueue(BOOKING_CONFIRMED_QUEUE);
        Queue bookingDlq = QueueBuilder.durable(BOOKING_CONFIRMED_QUEUE + DLQ_SUFFIX).build();
        Queue review = inputQueue(REVIEW_SUBMITTED_QUEUE);
        Queue reviewDlq = QueueBuilder.durable(REVIEW_SUBMITTED_QUEUE + DLQ_SUFFIX).build();
        Queue completed = inputQueue(RIDE_COMPLETED_QUEUE);
        Queue completedDlq = QueueBuilder.durable(RIDE_COMPLETED_QUEUE + DLQ_SUFFIX).build();
        Queue cancelled = inputQueue(BOOKING_CANCELLED_QUEUE);
        Queue cancelledDlq = QueueBuilder.durable(BOOKING_CANCELLED_QUEUE + DLQ_SUFFIX).build();

        return new Declarables(
                booking, bookingDlq, review, reviewDlq, completed, completedDlq, cancelled, cancelledDlq,
                BindingBuilder.bind(booking).to(eventsExchange).with(props.getRouting().getBookingConfirmed()),
                BindingBuilder.bind(review).to(eventsExchange).with(props.getRouting().getReviewSubmitted()),
                // Avis publie review.created sur SON exchange (avis.events), pas sur roadmates.events
                BindingBuilder.bind(review).to(avisExchange).with(props.getRouting().getReviewSubmitted()),
                BindingBuilder.bind(completed).to(eventsExchange).with(props.getRouting().getRideCompleted()),
                BindingBuilder.bind(cancelled).to(eventsExchange).with(props.getRouting().getBookingCancelled()),
                BindingBuilder.bind(completedDlq).to(deadLetterExchange).with(RIDE_COMPLETED_QUEUE + DLQ_SUFFIX),
                BindingBuilder.bind(cancelledDlq).to(deadLetterExchange).with(BOOKING_CANCELLED_QUEUE + DLQ_SUFFIX),
                BindingBuilder.bind(bookingDlq).to(deadLetterExchange).with(BOOKING_CONFIRMED_QUEUE + DLQ_SUFFIX),
                BindingBuilder.bind(reviewDlq).to(deadLetterExchange).with(REVIEW_SUBMITTED_QUEUE + DLQ_SUFFIX));
    }

    private Queue inputQueue(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(name + DLQ_SUFFIX)
                .build();
    }

    /**
     * JSON. Le type cible est deduit du parametre du @RabbitListener (et non de l'en-tete __TypeId__),
     * car les autres microservices n'ont pas nos classes dans leur propre package.
     */
    @Bean
    public MessageConverter jacksonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}