package tn.esprit.autoloc.avis.messaging.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class EventVersionCompatibilityTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void acceptsExistingBookingCancelledPayloadWithoutVersion() throws Exception {
        BookingCancelledEvent event = objectMapper.readValue(
                """
                        {"eventId":"event-1","bookingId":"booking-1","reason":"annulation"}
                        """,
                BookingCancelledEvent.class);

        assertEquals("event-1", event.eventId());
        assertNull(event.eventVersion());
    }

    @Test
    void readsVersionedBookingCancelledPayload() throws Exception {
        BookingCancelledEvent event = objectMapper.readValue(
                """
                        {"eventId":"event-1","bookingId":"booking-1","eventVersion":1}
                        """,
                BookingCancelledEvent.class);

        assertEquals(1, event.eventVersion());
    }
}
