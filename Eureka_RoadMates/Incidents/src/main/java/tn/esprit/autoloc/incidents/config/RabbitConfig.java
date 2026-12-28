package tn.esprit.autoloc.incidents.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class RabbitConfig {

    public static final String COMMUNITY_QUEUE =
            "incidents.community.assessment";
    public static final String COMMUNITY_DLQ =
            "incidents.community.assessment.dlq";

    public static final String PRIORITY_QUEUE =
            "incidents.priority.analysis";
    public static final String PRIORITY_DLQ =
            "incidents.priority.analysis.dlq";

    public static final String EVENTS_EXCHANGE = "roadmates.events";
    public static final String SOS_ROUTING_KEY = "sos.triggered";

    @Bean
    Queue communityQueue() {
        return QueueBuilder.durable(COMMUNITY_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", COMMUNITY_DLQ)
                .build();
    }

    @Bean
    Queue communityDeadLetterQueue() {
        return QueueBuilder.durable(COMMUNITY_DLQ).build();
    }

    @Bean
    Queue priorityQueue() {
        return QueueBuilder.durable(PRIORITY_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", PRIORITY_DLQ)
                .build();
    }

    @Bean
    Queue priorityDeadLetterQueue() {
        return QueueBuilder.durable(PRIORITY_DLQ).build();
    }

    @Bean
    TopicExchange roadmatesEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}