package tn.esprit.autoloc.fidelite.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.autoloc.fidelite.config.MessagingProperties;

/**
 * Topologie : exchange topic partage "roadmates.events".
 * Fidelite possede 2 queues d'entree (chacune avec sa dead-letter queue) et publie sur le meme exchange.
 */
@Configuration
public class RabbitConfig {

    public static final String BOOKING_CONFIRMED_QUEUE = "fidelite.booking-confirmed";
    public static final String REVIEW_SUBMITTED_QUEUE = "fidelite.review-submitted";
    public static final String DEAD_LETTER_EXCHANGE = "fidelite.dlx";
    private static final String DLQ_SUFFIX = ".dlq";

    @Bean
    public TopicExchange eventsExchange(MessagingProperties props) {
        return new TopicExchange(props.getExchange(), true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Declarables fideliteTopology(TopicExchange eventsExchange, DirectExchange deadLetterExchange,
                                        MessagingProperties props) {
        Queue booking = inputQueue(BOOKING_CONFIRMED_QUEUE);
        Queue bookingDlq = QueueBuilder.durable(BOOKING_CONFIRMED_QUEUE + DLQ_SUFFIX).build();
        Queue review = inputQueue(REVIEW_SUBMITTED_QUEUE);
        Queue reviewDlq = QueueBuilder.durable(REVIEW_SUBMITTED_QUEUE + DLQ_SUFFIX).build();

        return new Declarables(
                booking, bookingDlq, review, reviewDlq,
                BindingBuilder.bind(booking).to(eventsExchange).with(props.getRouting().getBookingConfirmed()),
                BindingBuilder.bind(review).to(eventsExchange).with(props.getRouting().getReviewSubmitted()),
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
