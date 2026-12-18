package tn.esprit.autoloc.trajets.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Mémorise les événements RabbitMQ déjà traités (idempotence : un eventId n'est appliqué qu'une fois). */
@Entity
@Table(name = "processed_events")
@Getter @NoArgsConstructor
public class ProcessedEvent {
    @Id
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(length = 40)
    private String type;

    @Column(name = "processed_at")
    private LocalDateTime processedAt = LocalDateTime.now();

    public ProcessedEvent(String eventId, String type) {
        this.eventId = eventId;
        this.type = type;
    }
}
