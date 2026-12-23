package tn.esprit.autoloc.paiement.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Table d'idempotence pour les evenements RabbitMQ et credits recompenses :
 * un meme eventId n'est jamais traite deux fois (meme en cas de redelivery AMQP).
 */
@Entity
@Table(name = "processed_events")
public class ProcessedEvent {
    @Id
    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(length = 500)
    private String summary;

    @Column(name = "processed_at", nullable = false, updatable = false)
    private Instant processedAt = Instant.now();

    protected ProcessedEvent() { }

    public ProcessedEvent(String eventId, String eventType, String summary) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.summary = summary;
    }

    public String getEventId() { return eventId; }
    public String getEventType() { return eventType; }
    public String getSummary() { return summary; }
    public Instant getProcessedAt() { return processedAt; }
}
