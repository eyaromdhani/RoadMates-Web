package tn.esprit.autoloc.fidelite.service;

import tn.esprit.autoloc.fidelite.entity.Badge;
import tn.esprit.autoloc.fidelite.repository.BadgeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import java.util.List;
import java.util.UUID;

@Service
public class BadgeService {
    private final BadgeRepository repository;

    public BadgeService(BadgeRepository repository) {
        this.repository = repository;
    }

    public List<Badge> findAll() { return repository.findAll(); }

    public Badge findById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Badge introuvable : " + id));
    }

    public Badge create(Badge b) {
        validate(b, null);
        b.setId(null);
        return repository.save(b);
    }

    /** Un badge sans condition ferait echouer l'attribution des points de TOUS les utilisateurs : refuse des la creation. */
    private void validate(Badge b, UUID currentId) {
        if (b.getCode() == null || b.getCode().isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le code du badge est obligatoire");
        }
        b.setCode(b.getCode().trim());
        if (b.getName() == null || b.getName().isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le nom du badge est obligatoire");
        }
        if (b.getConditionType() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "La condition du badge est obligatoire");
        }
        if (b.getThreshold() <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le seuil du badge doit être supérieur à 0");
        }
        repository.findByCode(b.getCode()).ifPresent(other -> {
            if (!other.getId().equals(currentId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "Un badge avec le code " + b.getCode() + " existe déjà");
            }
        });
    }

    public Badge update(UUID id, Badge data) {
        Badge b = findById(id);
        validate(data, id);
        b.setCode(data.getCode());
        b.setName(data.getName());
        b.setDescription(data.getDescription());
        b.setConditionType(data.getConditionType());
        b.setThreshold(data.getThreshold());
        return repository.save(b);
    }

    public void delete(UUID id) { repository.deleteById(id); }
}