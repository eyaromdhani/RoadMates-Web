package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReviewRightRequestDtoTest {

    @Test
    void ignoresServerManagedFieldsFromRequestJson() throws Exception {
        ReviewRightRequestDto request = new ObjectMapper().readValue("""
                {
                  "id": "client-id",
                  "rideId": "ride-1",
                  "reviewerId": "user-1",
                  "revieweeId": "user-2",
                  "status": "USED",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "reminderSent": true
                }
                """, ReviewRightRequestDto.class);

        var right = request.toEntity();
        assertNull(right.getId());
        assertNull(right.getStatus());
        assertNull(right.getCreatedAt());
        assertFalse(right.isReminderSent());
    }
}
