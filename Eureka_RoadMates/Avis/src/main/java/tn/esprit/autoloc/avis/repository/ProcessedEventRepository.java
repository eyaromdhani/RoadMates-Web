package tn.esprit.autoloc.avis.repository;

import org.springframework.data.mongodb.repository.MongoRepository;
import tn.esprit.autoloc.avis.entity.ProcessedEvent;

public interface ProcessedEventRepository extends MongoRepository<ProcessedEvent, String> {
}
