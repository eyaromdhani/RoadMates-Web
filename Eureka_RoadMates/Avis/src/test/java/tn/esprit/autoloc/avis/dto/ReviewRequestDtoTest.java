package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReviewRequestDtoTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validatesRequiredParticipantsAndRating() {
        ReviewRequestDto request = new ReviewRequestDto();

        assertEquals(4, validator.validate(request).size());
    }

    @Test
    void ignoresServerManagedFieldsFromRequestJson() throws Exception {
        ReviewRequestDto request = objectMapper.readValue("""
                {
                  "id": "client-id",
                  "rideId": "ride-1",
                  "reviewerId": "user-1",
                  "revieweeId": "user-2",
                  "rating": 5,
                  "status": "USED",
                  "createdAt": "2026-01-01T00:00:00Z",
                  "reminderSent": true
                }
                """, ReviewRequestDto.class);

        var review = request.toEntity();
        assertNull(review.getId());
        assertNull(review.getCreatedAt());
        assertEquals("ride-1", review.getRideId());
        assertFalse(validator.validate(request).stream().anyMatch(v -> v.getPropertyPath().toString().equals("rating")));
    }
}
