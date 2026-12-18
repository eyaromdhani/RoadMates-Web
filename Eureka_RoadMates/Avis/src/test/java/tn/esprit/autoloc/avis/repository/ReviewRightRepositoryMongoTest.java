package tn.esprit.autoloc.avis.repository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.boot.test.autoconfigure.data.mongo.DataMongoTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tn.esprit.autoloc.avis.entity.ReviewRight;
import tn.esprit.autoloc.avis.entity.RightStatus;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataMongoTest(properties = "spring.data.mongodb.auto-index-creation=true")
@Testcontainers(disabledWithoutDocker = true)
class ReviewRightRepositoryMongoTest {

    @Container
    private static final MongoDBContainer MONGO = new MongoDBContainer(
            DockerImageName.parse("mongo:7.0"));

    @Autowired
    private ReviewRightRepository repository;

    @DynamicPropertySource
    static void configureMongo(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", MONGO::getReplicaSetUrl);
    }

    @BeforeEach
    void clearCollection() {
        repository.deleteAll();
    }

    @Test
    void persistsAndQueriesReviewRightByCompositeIdentity() {
        ReviewRight saved = repository.save(right("ride-1", "reviewer-1", "reviewee-1"));

        ReviewRight found = repository.findByRideIdAndReviewerIdAndRevieweeId(
                "ride-1", "reviewer-1", "reviewee-1").orElseThrow();

        assertEquals(saved.getId(), found.getId());
        assertEquals(RightStatus.PENDING, found.getStatus());
    }

    @Test
    void enforcesUniqueRideReviewerRevieweeIndexInMongoDb() {
        repository.save(right("ride-1", "reviewer-1", "reviewee-1"));

        assertThrows(DuplicateKeyException.class, () ->
                repository.save(right("ride-1", "reviewer-1", "reviewee-1")));
    }

    private ReviewRight right(String rideId, String reviewerId, String revieweeId) {
        ReviewRight right = new ReviewRight();
        right.setRideId(rideId);
        right.setReviewerId(reviewerId);
        right.setRevieweeId(revieweeId);
        right.setStatus(RightStatus.PENDING);
        right.setCreatedAt(new Date());
        right.setExpiresAt(new Date(System.currentTimeMillis() + 60_000));
        return right;
    }
}
