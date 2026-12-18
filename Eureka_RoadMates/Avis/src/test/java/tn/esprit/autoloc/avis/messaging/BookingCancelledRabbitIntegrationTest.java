package tn.esprit.autoloc.avis.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tn.esprit.autoloc.avis.AvisApplication;
import tn.esprit.autoloc.avis.entity.ProcessedEvent;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;
import tn.esprit.autoloc.avis.messaging.event.BookingCancelledEvent;
import tn.esprit.autoloc.avis.repository.ProcessedEventRepository;
import tn.esprit.autoloc.avis.repository.ReviewRightRepository;

import java.time.Duration;
import java.util.Date;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(
        classes = AvisApplication.class,
        properties = {
                "eureka.client.enabled=false",
                "eureka.client.register-with-eureka=false",
                "eureka.client.fetch-registry=false",
                "spring.data.mongodb.auto-index-creation=true"
        })
@Testcontainers(disabledWithoutDocker = true)
class BookingCancelledRabbitIntegrationTest {

    @Container
    private static final MongoDBContainer MONGO = new MongoDBContainer(
            DockerImageName.parse("mongo:7.0"));

    @Container
    private static final RabbitMQContainer RABBIT = new RabbitMQContainer(
            DockerImageName.parse("rabbitmq:3.13-management"));

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ReviewRightRepository reviewRightRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @DynamicPropertySource
    static void configureContainers(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
    }

    @BeforeEach
    void clearCollections() {
        reviewRightRepository.deleteAll();
        processedEventRepository.deleteAll();
    }

    @Test
    void consumesCancellationPersistsDeduplicationAndIgnoresRedelivery() {
        ReviewRight right = new ReviewRight();
        right.setBookingId("booking-77");
        right.setRideId("ride-1");
        right.setReviewerId("passenger-1");
        right.setRevieweeId("driver-1");
        right.setStatus(RightStatus.PENDING);
        right.setCreatedAt(new Date());
        right.setExpiresAt(new Date(System.currentTimeMillis() + 60_000));
        ReviewRight saved = reviewRightRepository.save(right);

        BookingCancelledEvent event = new BookingCancelledEvent(
                "event-77", "booking-77", "annulation test", null, MessagingConstants.EVENT_VERSION);
        rabbitTemplate.convertAndSend(
                MessagingConstants.RESERVATION_EXCHANGE, MessagingConstants.RK_BOOKING_CANCELLED, event);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(RightStatus.CANCELLED,
                    reviewRightRepository.findById(saved.getId()).orElseThrow().getStatus());
            assertEquals(true, processedEventRepository.existsById("booking.cancelled:event-77"));
        });

        rabbitTemplate.convertAndSend(
                MessagingConstants.RESERVATION_EXCHANGE, MessagingConstants.RK_BOOKING_CANCELLED, event);

        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            assertEquals(RightStatus.CANCELLED,
                    reviewRightRepository.findById(saved.getId()).orElseThrow().getStatus());
            assertEquals(1, processedEventRepository.count());
        });
    }
}
