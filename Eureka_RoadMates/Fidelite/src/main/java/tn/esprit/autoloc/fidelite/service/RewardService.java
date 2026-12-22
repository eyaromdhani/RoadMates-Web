package tn.esprit.autoloc.fidelite.service;

import tn.esprit.autoloc.fidelite.entity.Reward;
import tn.esprit.autoloc.fidelite.repository.RewardRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import java.util.List;
import java.util.UUID;

@Service
public class RewardService {
    private final RewardRepository repository;

    public RewardService(RewardRepository repository) {
        this.repository = repository;
    }

    public List<Reward> findAll() { return repository.findAll(); }

    public List<Reward> findActive() { return repository.findByActiveTrue(); }

    public Reward findById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Récompense introuvable : " + id));
    }

    public Reward create(Reward r) {
        validate(r);
        r.setId(null);   // toujours une creation, jamais une mise a jour deguisee
        return repository.save(r);
    }

    /** Un cout ou un credit <= 0 permettrait de GAGNER des points en "echangeant" : refuse des la creation. */
    private static void validate(Reward r) {
        if (r.getName() == null || r.getName().isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le nom de la récompense est obligatoire");
        }
        if (r.getPointsCost() <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le coût en points doit être supérieur à 0");
        }
        if (r.getCreditAmountDT() == null || r.getCreditAmountDT().signum() <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Le crédit en DT doit être supérieur à 0");
        }
    }

    public Reward update(UUID id, Reward data) {
        validate(data);
        Reward r = findById(id);
        r.setName(data.getName().trim());
        r.setPointsCost(data.getPointsCost());
        r.setCreditAmountDT(data.getCreditAmountDT());
        r.setActive(data.isActive());
        return repository.save(r);
    }

    public void delete(UUID id) { repository.deleteById(id); }
}