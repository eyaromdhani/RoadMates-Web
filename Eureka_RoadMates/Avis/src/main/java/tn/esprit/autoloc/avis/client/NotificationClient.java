package tn.esprit.autoloc.avis.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import tn.esprit.autoloc.avis.client.dto.NotificationRequestDto;

import java.util.Map;

@FeignClient(name = "${clients.notification.name}", contextId = "notificationClient")
public interface NotificationClient {

    @PostMapping("/api/notifications")
    Map<String, Object> createNotification(@RequestBody NotificationRequestDto request);
}
