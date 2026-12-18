package tn.esprit.autoloc.incidents.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class RabbitConfig {

    public static final String COMMUNITY_QUEUE = "incidents.community.assessment";
    public static final String COMMUNITY_DLQ = "incidents.community.assessment.dlq";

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
    MessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    public static final String SOS_QUEUE = "incidents.sos.created";
    public static final String SOS_DLQ = "incidents.sos.created.dlq";

    @Bean
    Queue sosQueue() {
        return QueueBuilder.durable(SOS_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", SOS_DLQ)
                .build();
    }

    @Bean
    Queue sosDeadLetterQueue() {
        return QueueBuilder.durable(SOS_DLQ).build();
    }

    public static final String PRIORITY_QUEUE = "incidents.priority.analysis";
    public static final String PRIORITY_DLQ = "incidents.priority.analysis.dlq";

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
}