package tn.esprit.autoloc.trajets.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.autoloc.trajets.entity.ProcessedEvent;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, String> {
}
