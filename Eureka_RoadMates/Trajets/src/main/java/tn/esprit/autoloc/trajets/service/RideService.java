package tn.esprit.autoloc.trajets.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.esprit.autoloc.trajets.entity.Ride;
import tn.esprit.autoloc.trajets.entity.RideStatus;
import tn.esprit.autoloc.trajets.repository.RideRepository;

import java.util.List;
import java.util.UUID;

/**
 * Lecture et suppression simples. Les opérations métier (publier, modifier, annuler, démarrer,
 * terminer) sont dans RideWorkflowService.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class RideService {

    private final RideRepository rideRepo;

    @Transactional(readOnly = true)
    public List<Ride> findAll() {
        return rideRepo.findAll();
    }

    @Transactional(readOnly = true)
    public List<Ride> search(String from, String to) {
        if (from != null && to != null) {
            return rideRepo.findByFromCityIgnoreCaseAndToCityIgnoreCase(from, to);
        }
        return rideRepo.findAll();
    }

    @Transactional(readOnly = true)
    public List<Ride> findByDriver(UUID driverId) {
        return rideRepo.findByDriverId(driverId);
    }

    @Transactional(readOnly = true)
    public Ride findById(Long id) {
        return rideRepo.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Ride not found: " + id));
    }

    /** Suppression physique : réservée aux trajets annulés ou terminés (l'historique reste sinon). */
    public void delete(Long id) {
        Ride r = findById(id);
        if (r.getStatus() != RideStatus.CANCELLED && r.getStatus() != RideStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Suppression impossible : annulez ou terminez d'abord le trajet (statut " + r.getStatus() + ")");
        }
        rideRepo.delete(r);
    }
}
