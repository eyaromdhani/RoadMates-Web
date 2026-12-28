package tn.esprit.autoloc.avis.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ReviewReportDto {

    @NotBlank(message = "Le motif de contestation est obligatoire")
    private String reason;
}
