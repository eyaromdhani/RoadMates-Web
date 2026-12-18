package tn.esprit.autoloc.incidents.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.autoloc.incidents.entity.IncidentConfirmation;

import java.util.List;

@Repository
public interface IncidentConfirmationRepository extends MongoRepository<IncidentConfirmation, String> {
    List<IncidentConfirmation> findByIncidentId(String incidentId);
    boolean existsByIncidentIdAndUserId(String incidentId, Long userId);
    long countByIncidentIdAndConfirmed(String incidentId, Boolean confirmed);
}