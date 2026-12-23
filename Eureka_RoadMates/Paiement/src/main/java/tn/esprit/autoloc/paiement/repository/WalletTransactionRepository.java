package tn.esprit.autoloc.paiement.repository;

import tn.esprit.autoloc.paiement.entity.WalletTransaction;
import tn.esprit.autoloc.paiement.entity.WalletTransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {
    List<WalletTransaction> findByWalletOwnerIdOrderByCreatedAtDesc(String ownerId);
    Optional<WalletTransaction> findFirstByWalletOwnerIdAndDescriptionContainingOrderByCreatedAtDesc(
            String ownerId, String description);
    boolean existsByWalletOwnerId(String ownerId);

    @Query("select coalesce(sum(t.amount), 0) from WalletTransaction t " +
            "where t.wallet.ownerId = :ownerId and t.type = :type and t.createdAt >= :since")
    BigDecimal sumAmountByOwnerIdAndTypeSince(@Param("ownerId") String ownerId,
                                              @Param("type") WalletTransactionType type,
                                              @Param("since") Instant since);
}
