package tn.esprit.autoloc.avis.client.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationRequestDto {
    private String userId;
    private String type;
    private String title;
    private String content;
    private String refId;
}
