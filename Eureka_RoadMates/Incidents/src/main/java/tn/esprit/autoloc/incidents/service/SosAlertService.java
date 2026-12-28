package tn.esprit.autoloc.incidents.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.incidents.entity.SosAlert;
import tn.esprit.autoloc.incidents.entity.SosStatus;
import tn.esprit.autoloc.incidents.event.IncidentRabbitPublisher;
import tn.esprit.autoloc.incidents.event.SosAlertCreatedEvent;
import tn.esprit.autoloc.incidents.repository.SosAlertRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SosAlertService {

    private final SosAlertRepository repository;
    private final IncidentRabbitPublisher eventPublisher;

    public SosAlertService(
            SosAlertRepository repository,
            IncidentRabbitPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    public SosAlert create(SosAlert alert) {
        alert.setId(null);
        alert.setStatus(SosStatus.ACTIVE);
        alert.setResolvedAt(null);
        alert.setCreatedAt(LocalDateTime.now());
        alert.setUpdatedAt(LocalDateTime.now());

        SosAlert saved = repository.save(alert);

        eventPublisher.publishSosAlertCreated(new SosAlertCreatedEvent(
                "sos:" + saved.getId(),
                saved.getId(),
                saved.getUserId(),
                saved.getTripId(),
                saved.getLatitude(),
                saved.getLongitude(),
                saved.getMessage(),
                saved.getCreatedAt()
        ));

        return saved;
    }

    public List<SosAlert> findAll(SosStatus status, Long userId) {
        if (status != null && userId != null) {
            return repository.findByUserIdAndStatus(userId, status);
        }
        if (status != null) {
            return repository.findByStatus(status);
        }
        if (userId != null) {
            return repository.findByUserId(userId);
        }
        return repository.findAll();
    }

    public SosAlert findById(String id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Alerte SOS introuvable : " + id));
    }

    public SosAlert update(String id, SosAlert data) {
        SosAlert existing = findById(id);
        existing.setTripId(data.getTripId());
        existing.setLatitude(data.getLatitude());
        existing.setLongitude(data.getLongitude());
        existing.setMessage(data.getMessage());

        if (data.getStatus() != null) {
            existing.setStatus(data.getStatus());
            if (data.getStatus() == SosStatus.RESOLVED
                    || data.getStatus() == SosStatus.FALSE_ALARM) {
                existing.setResolvedAt(LocalDateTime.now());
            } else {
                existing.setResolvedAt(null);
            }
        }

        existing.setUpdatedAt(LocalDateTime.now());
        return repository.save(existing);
    }

    public void delete(String id) {
        findById(id);
        repository.deleteById(id);
    }
}