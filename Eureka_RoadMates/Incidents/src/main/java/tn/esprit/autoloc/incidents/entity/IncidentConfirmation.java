package tn.esprit.autoloc.incidents.entity;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "incident_confirmations")
public class IncidentConfirmation {

    @Id
    private String id;

    @NotBlank(message = "L'incident est obligatoire")
    private String incidentId;                  // incident confirmé

    @NotNull(message = "L'utilisateur est obligatoire")
    private Long userId;                        // utilisateur qui confirme

    @NotNull(message = "Le champ confirmed est obligatoire")
    private Boolean confirmed;                  // true = confirme, false = infirme

    private String comment;
    private LocalDateTime createdAt;

    public IncidentConfirmation() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getIncidentId() { return incidentId; }
    public void setIncidentId(String incidentId) { this.incidentId = incidentId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Boolean getConfirmed() { return confirmed; }
    public void setConfirmed(Boolean confirmed) { this.confirmed = confirmed; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}