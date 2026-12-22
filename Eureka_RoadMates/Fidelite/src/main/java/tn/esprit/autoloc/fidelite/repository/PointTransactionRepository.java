package tn.esprit.autoloc.fidelite.repository;

import tn.esprit.autoloc.fidelite.entity.PointTransaction;
import tn.esprit.autoloc.fidelite.entity.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointTransactionRepository extends JpaRepository<PointTransaction, UUID> {
    List<PointTransaction> findByAccountIdOrderByCreatedAtDesc(UUID accountId);
    Optional<PointTransaction> findByEventId(UUID eventId);
    long countByAccountIdAndType(UUID accountId, TransactionType type);

    /** Points gagnes depuis toujours (les echanges, negatifs, sont exclus) : base du niveau et des badges de points. */
    @Query("select coalesce(sum(t.points), 0L) from PointTransaction t where t.account.id = :accountId and t.points > 0")
    long sumEarnedPoints(@Param("accountId") UUID accountId);
    List<PointTransaction> findByAccountIdAndTypeAndCreatedAtAfter(UUID accountId, TransactionType type, java.time.Instant since);
}