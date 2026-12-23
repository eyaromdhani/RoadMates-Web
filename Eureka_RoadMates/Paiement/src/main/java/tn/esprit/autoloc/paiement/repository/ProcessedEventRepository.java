package tn.esprit.autoloc.paiement.repository;

import tn.esprit.autoloc.paiement.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
    List<ProcessedEvent> findAllByOrderByProcessedAtDesc();
}
