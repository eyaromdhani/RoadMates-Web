package tn.esprit.autoloc.avis.messaging;

public final class MessagingConstants {

    private MessagingConstants() {}

    // Exchanges
    public static final String AVIS_EXCHANGE = "avis.events";
    public static final String RESERVATION_EXCHANGE = "reservation.events";
    public static final String AVIS_DEAD_LETTER_EXCHANGE = "avis.dead-letter";

    // Routing keys consommées
    public static final String RK_BOOKING_CANCELLED = "booking.cancelled";

    // Routing keys publiées
    public static final String RK_REVIEW_CREATED = "review.created";
    public static final String RK_TRUSTSCORE_UPDATED = "trustscore.updated";
    public static final String RK_REPUTATION_LOW = "reputation.low";
    public static final String RK_REVIEW_REMINDER = "review.reminder";

    // Files
    public static final String BOOKING_CANCELLED_QUEUE = "avis.booking-cancelled";
    public static final String BOOKING_CANCELLED_DEAD_LETTER_QUEUE = "avis.booking-cancelled.dlq";
    public static final String FIDELITE_QUEUE = "fidelite.avis-events";
    public static final String NOTIFICATION_QUEUE = "notification.avis-events";
    public static final String RK_BOOKING_CANCELLED_DEAD_LETTER = "booking.cancelled.dead";

    public static final int EVENT_VERSION = 1;
}