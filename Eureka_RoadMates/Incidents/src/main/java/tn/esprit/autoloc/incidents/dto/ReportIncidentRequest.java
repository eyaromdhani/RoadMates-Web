package tn.esprit.autoloc.incidents.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import tn.esprit.autoloc.incidents.entity.IncidentType;
import tn.esprit.autoloc.incidents.entity.Severity;

public record ReportIncidentRequest(
        @NotNull(message = "Le type est obligatoire")
        IncidentType type,

        @NotNull(message = "La gravité est obligatoire")
        Severity severity,

        @NotBlank(message = "La description est obligatoire")
        String description,

        @NotNull(message = "La latitude est obligatoire")
        @DecimalMin(value = "-90.0")
        @DecimalMax(value = "90.0")
        Double latitude,

        @NotNull(message = "La longitude est obligatoire")
        @DecimalMin(value = "-180.0")
        @DecimalMax(value = "180.0")
        Double longitude,

        @NotNull(message = "Le trajet est obligatoire")
        Long tripId,

        @NotNull(message = "Le déclarant est obligatoire")
        Long reporterId
) {
}