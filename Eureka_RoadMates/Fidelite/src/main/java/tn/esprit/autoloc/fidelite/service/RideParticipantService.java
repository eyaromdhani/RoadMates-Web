package tn.esprit.autoloc.fidelite.service;

import tn.esprit.autoloc.fidelite.entity.RideParticipant;
import tn.esprit.autoloc.fidelite.entity.Role;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.autoloc.fidelite.repository.RideParticipantRepository;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;

@Service
public class RideParticipantService {
    private final RideParticipantRepository repository;

    public RideParticipantService(RideParticipantRepository repository) {
        this.repository = repository;
    }

    public List<RideParticipant> findAll() { return repository.findAll(); }

    public RideParticipant findById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Participant introuvable : " + id));
    }

    public List<RideParticipant> findByRide(String rideId) { return repository.findByRideId(rideId); }

    public List<RideParticipant> findByUser(String userId) { return repository.findByUserId(userId); }

    public RideParticipant create(RideParticipant p) { return repository.save(p); }

    /** Enregistre un participant une seule fois par trajet (idempotent : rejouer BookingConfirmed est sans effet). */
    @Transactional
    public void register(String rideId, String userId, Role role) {
        if (!repository.existsByRideIdAndUserId(rideId, userId)) {
            RideParticipant p = new RideParticipant();
            p.setRideId(rideId);
            p.setUserId(userId);
            p.setRole(role);
            repository.save(p);
        }
    }

    public void delete(UUID id) { repository.deleteById(id); }
}
