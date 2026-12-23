package tn.esprit.autoloc.avis.client;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tn.esprit.autoloc.avis.client.dto.NotificationRequestDto;
import tn.esprit.autoloc.avis.exception.RemoteServiceUnavailableException;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationBridge {

    private final NotificationClient notificationClient;
    private final InterServiceCallExecutor interServiceCallExecutor;

    /**
     * Envoie une notification synchrone au MS Notification avec résilience.
     * Retourne true si l'envoi a réussi, false sinon.
     */
    public boolean send(String userId, String type, String title, String content, String refId) {
        if (userId == null || userId.isBlank()) {
            return false;
        }
        try {
            NotificationRequestDto payload = new NotificationRequestDto(userId, type, title, content, refId);
            interServiceCallExecutor.execute(
                    "notification",
                    "POST /api/notifications",
                    () -> notificationClient.createNotification(payload));
            return true;
        } catch (FeignException | RemoteServiceUnavailableException e) {
            log.warn("Notification {} non envoyée à {} : {}", type, userId, e.getMessage());
            return false;
        }
    }
}
