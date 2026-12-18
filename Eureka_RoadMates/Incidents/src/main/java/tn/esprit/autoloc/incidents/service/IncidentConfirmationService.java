package tn.esprit.autoloc.incidents.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.incidents.entity.Incident;
import tn.esprit.autoloc.incidents.entity.IncidentConfirmation;
import tn.esprit.autoloc.incidents.event.IncidentRabbitPublisher;
import tn.esprit.autoloc.incidents.repository.IncidentConfirmationRepository;
import tn.esprit.autoloc.incidents.repository.IncidentRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class IncidentConfirmationService {

    private final IncidentConfirmationRepository repository;
    private final IncidentRepository incidentRepository;
    private final IncidentRabbitPublisher eventPublisher;

    public IncidentConfirmationService(
            IncidentConfirmationRepository repository,
            IncidentRepository incidentRepository,
            IncidentRabbitPublisher eventPublisher) {
        this.repository = repository;
        this.incidentRepository = incidentRepository;
        this.eventPublisher = eventPublisher;
    }

    public IncidentConfirmation create(IncidentConfirmation confirmation) {
        Incident incident = incidentRepository.findById(confirmation.getIncidentId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Incident introuvable : " + confirmation.getIncidentId()));

        if (repository.existsByIncidentIdAndUserId(
                confirmation.getIncidentId(), confirmation.getUserId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cet utilisateur a déjà donné son avis sur cet incident");
        }

        if (incident.getReporterId() != null
                && incident.getReporterId().equals(confirmation.getUserId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Le déclarant ne peut pas confirmer son propre incident");
        }

        confirmation.setId(null);
        confirmation.setCreatedAt(LocalDateTime.now());

        IncidentConfirmation saved = repository.save(confirmation);
        eventPublisher.publishConfirmationChanged(saved.getIncidentId());
        return saved;
    }

    public List<IncidentConfirmation> findAll(String incidentId) {
        if (incidentId != null) {
            return repository.findByIncidentId(incidentId);
        }
        return repository.findAll();
    }

    public IncidentConfirmation findById(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Confirmation introuvable : " + id));
    }

    public IncidentConfirmation update(String id, IncidentConfirmation data) {
        IncidentConfirmation existing = findById(id);
        existing.setConfirmed(data.getConfirmed());
        existing.setComment(data.getComment());

        IncidentConfirmation saved = repository.save(existing);
        eventPublisher.publishConfirmationChanged(existing.getIncidentId());
        return saved;
    }

    public void delete(String id) {
        IncidentConfirmation existing = findById(id);
        repository.deleteById(id);
        eventPublisher.publishConfirmationChanged(existing.getIncidentId());
    }
}