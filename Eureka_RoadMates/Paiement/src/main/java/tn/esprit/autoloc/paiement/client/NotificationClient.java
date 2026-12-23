package tn.esprit.autoloc.paiement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import tn.esprit.autoloc.paiement.client.dto.CreateNotificationRequest;
import java.util.Map;

@FeignClient(name = "notification")
public interface NotificationClient {

    @PostMapping("/api/notifications")
    Map<String, Object> createNotification(
            @RequestParam(value = "eventId", required = false) String eventId,
            @RequestBody CreateNotificationRequest request);
}
