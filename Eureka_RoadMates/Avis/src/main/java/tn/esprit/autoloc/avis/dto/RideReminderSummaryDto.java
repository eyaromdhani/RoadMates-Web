package tn.esprit.autoloc.avis.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RideReminderSummaryDto {
    private String rideId;
    private int pendingChecked;
    private int cancelledRights;
    private int remindedCount;
    private int failedNotifications;
}
