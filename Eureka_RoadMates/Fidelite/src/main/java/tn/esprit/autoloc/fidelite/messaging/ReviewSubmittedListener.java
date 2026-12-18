package tn.esprit.autoloc.fidelite.messaging;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.fidelite.messaging.event.ReviewSubmittedEvent;
import tn.esprit.autoloc.fidelite.service.ReviewRewardService;

/** MS5 -> Fidelite : +5 points a l'auteur d'un avis (s'il a reellement participe au trajet). */
@Component
@RequiredArgsConstructor
public class ReviewSubmittedListener {
    private final ReviewRewardService reviewRewards;

    @RabbitListener(queues = RabbitConfig.REVIEW_SUBMITTED_QUEUE)
    public void onReviewSubmitted(ReviewSubmittedEvent event) {
        reviewRewards.reward(event);
    }
}
