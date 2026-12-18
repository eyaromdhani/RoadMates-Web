package tn.esprit.autoloc.incidents.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.autoloc.incidents.entity.SosAlert;
import tn.esprit.autoloc.incidents.entity.SosStatus;

import java.util.List;

@Repository
public interface SosAlertRepository extends MongoRepository<SosAlert, String> {
    List<SosAlert> findByStatus(SosStatus status);
    List<SosAlert> findByUserId(Long userId);
    List<SosAlert> findByUserIdAndStatus(Long userId, SosStatus status);
}