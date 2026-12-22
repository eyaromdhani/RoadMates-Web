package tn.esprit.autoloc.fidelite.service;

import tn.esprit.autoloc.fidelite.entity.*;
import tn.esprit.autoloc.fidelite.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.esprit.autoloc.fidelite.config.FideliteRules;
import tn.esprit.autoloc.fidelite.exception.BusinessException;
import tn.esprit.autoloc.fidelite.messaging.event.RewardRedeemedEvent;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class LoyaltyService {
    public static final int POINTS_RIDE_COMPLETED = 10;
    private static final int POINTS_REVIEW_SUBMITTED = 5;
    private static final int SILVER_THRESHOLD = 100;
    private static final int GOLD_THRESHOLD = 300;

    private final LoyaltyAccountRepository repository;
    private final PointTransactionRepository transactionRepository;
    private final RewardRepository rewardRepository;
    private final BadgeRepository badgeRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final FideliteRules rules;
    private final ApplicationEventPublisher events;

    public LoyaltyService(LoyaltyAccountRepository repository,
                          PointTransactionRepository transactionRepository,
                          RewardRepository rewardRepository,
                          BadgeRepository badgeRepository,
                          UserBadgeRepository userBadgeRepository,
                          FideliteRules rules,
                          ApplicationEventPublisher events) {
        this.rules = rules;
        this.events = events;
        this.repository = repository;
        this.transactionRepository = transactionRepository;
        this.rewardRepository = rewardRepository;
        this.badgeRepository = badgeRepository;
        this.userBadgeRepository = userBadgeRepository;
    }

    public List<LoyaltyAccount> findAll() { return repository.findAll(); }

    public LoyaltyAccount findById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Compte introuvable : " + id));
    }

    public LoyaltyAccount findByUser(String userId) {
        return repository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND,
                        "Compte introuvable pour l'utilisateur : " + userId));
    }

    public List<PointTransaction> historique(String userId) {
        return transactionRepository.findByAccountIdOrderByCreatedAtDesc(findByUser(userId).getId());
    }

    public List<UserBadge> badges(String userId) {
        return userBadgeRepository.findByAccountId(findByUser(userId).getId());
    }

    @Transactional
    public LoyaltyAccount create(String userId) {
        if (repository.findByUserId(userId).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Compte déjà existant pour : " + userId);
        }
        LoyaltyAccount a = new LoyaltyAccount();
        a.setUserId(userId);
        return repository.save(a);
    }

    /** Ajoute des points (RideCompleted +10, ReviewSubmitted +5). Idempotent grâce à eventId. */
    @Transactional
    public PointTransaction earn(String userId, String rideId, TransactionType type, UUID eventId) {
        int points = (type == TransactionType.RIDE_COMPLETED) ? POINTS_RIDE_COMPLETED : POINTS_REVIEW_SUBMITTED;
        return earnPoints(userId, rideId, type, eventId, points);
    }

    /** Variante avec montant calcule par l'appelant (bonus conducteur, bonus de reputation...). */
    @Transactional
    public PointTransaction earnPoints(String userId, String rideId, TransactionType type, UUID eventId, int points) {
        if (type == TransactionType.REDEMPTION) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Utiliser l'échange pour une REDEMPTION");
        }
        if (eventId != null) {
            var existing = transactionRepository.findByEventId(eventId);
            if (existing.isPresent()) return existing.get();   // événement déjà traité
        }
        LoyaltyAccount a = repository.findByUserId(userId).orElseGet(() -> {
            LoyaltyAccount n = new LoyaltyAccount();
            n.setUserId(userId);
            return repository.save(n);
        });

        // Le niveau et les badges de points reposent sur les points GAGNES depuis toujours :
        // echanger des points contre du credit ne doit jamais faire redescendre de niveau.
        long lifetime = transactionRepository.sumEarnedPoints(a.getId()) + Math.max(points, 0);
        a.setPointsBalance(a.getPointsBalance() + points);
        a.setLevel(computeLevel(lifetime));
        repository.save(a);

        PointTransaction t = new PointTransaction();
        t.setAccount(a);
        t.setPoints(points);
        t.setType(type);
        t.setRideId(rideId);
        t.setEventId(eventId != null ? eventId : UUID.randomUUID());
        t = transactionRepository.save(t);

        checkBadges(a, lifetime);
        return t;
    }

    /**
     * Controles d'un echange (sans effet de bord) : recompense active, solde suffisant,
     * plafond de credit sur la periode glissante. Retourne la recompense visee.
     */
    @Transactional(readOnly = true)
    public Reward assertCanRedeem(String userId, UUID rewardId) {
        LoyaltyAccount a = findByUser(userId);
        Reward reward = rewardRepository.findById(rewardId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Récompense introuvable : " + rewardId));
        if (!reward.isActive()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Récompense inactive");
        }
        if (reward.getPointsCost() <= 0 || reward.getCreditAmountDT() == null
                || reward.getCreditAmountDT().signum() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Récompense mal configurée : coût ou crédit invalide");
        }
        if (a.getPointsBalance() < reward.getPointsCost()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Points insuffisants : " + a.getPointsBalance()
                    + " disponibles, " + reward.getPointsCost() + " requis");
        }
        FideliteRules.Redeem cap = rules.getRedeem();
        Instant since = Instant.now().minus(cap.getCapWindowDays(), ChronoUnit.DAYS);
        BigDecimal alreadyCredited = transactionRepository
                .findByAccountIdAndTypeAndCreatedAtAfter(a.getId(), TransactionType.REDEMPTION, since).stream()
                .map(PointTransaction::getCreditAmountDT)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal requested = reward.getCreditAmountDT() == null ? BigDecimal.ZERO : reward.getCreditAmountDT();
        if (alreadyCredited.add(requested).compareTo(cap.getCapDt()) > 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Plafond de " + cap.getCapDt() + " DT atteint sur "
                    + cap.getCapWindowDays() + " jours (déjà échangé : " + alreadyCredited + " DT)");
        }
        return reward;
    }

    /**
     * Échange = transaction REDEMPTION (points négatifs, rewardId et montant en DT).
     * A appeler via {@link RedemptionService} (qui verifie d'abord le Wallet chez MS3).
     * L'evenement RewardRedeemed est publie sur RabbitMQ seulement apres le commit.
     */
    @Transactional
    public PointTransaction applyRedemption(String userId, UUID rewardId) {
        Reward reward = assertCanRedeem(userId, rewardId);   // re-verifie dans la transaction
        LoyaltyAccount a = findByUser(userId);
        a.setPointsBalance(a.getPointsBalance() - reward.getPointsCost());
        repository.save(a);

        PointTransaction t = new PointTransaction();
        t.setAccount(a);
        t.setPoints(-reward.getPointsCost());
        t.setType(TransactionType.REDEMPTION);
        t.setReward(reward);
        t.setCreditAmountDT(reward.getCreditAmountDT());
        t.setEventId(UUID.randomUUID());
        t = transactionRepository.save(t);

        // Credit verse directement par RedemptionService : pas d'evenement (sinon un futur ecouteur crediterait deux fois)
        if (!rules.getRedeem().isCreditWalletDirectly()) {
            events.publishEvent(new RewardRedeemedEvent(t.getEventId(), userId, reward.getPointsCost(),
                    reward.getCreditAmountDT(), reward.getId().toString()));
        }
        return t;
    }

    /**
     * Annule un echange dont le credit Wallet n'a pas pu etre verse : les points sont rendus et la transaction
     * REDEMPTION supprimee (comme si l'echange n'avait jamais eu lieu). Le niveau ne change pas (points gagnes).
     */
    @Transactional
    public void revertRedemption(UUID transactionId) {
        PointTransaction t = transactionRepository.findById(transactionId).orElse(null);
        if (t == null || t.getType() != TransactionType.REDEMPTION) return;
        LoyaltyAccount a = t.getAccount();
        a.setPointsBalance(a.getPointsBalance() - t.getPoints());   // t.points est negatif
        repository.save(a);
        transactionRepository.delete(t);
    }

    @Transactional
    public void delete(UUID id) { repository.deleteById(id); }

    // BRONZE -> SILVER -> GOLD selon les points gagnés
    private Level computeLevel(long points) {
        if (points >= GOLD_THRESHOLD) return Level.GOLD;
        if (points >= SILVER_THRESHOLD) return Level.SILVER;
        return Level.BRONZE;
    }

    // Badge obtenu quand le seuil de la condition est atteint (ex. 10 trajets terminés)
    private void checkBadges(LoyaltyAccount a, long lifetimePoints) {
        long rides = transactionRepository.countByAccountIdAndType(a.getId(), TransactionType.RIDE_COMPLETED);
        long reviews = transactionRepository.countByAccountIdAndType(a.getId(), TransactionType.REVIEW_SUBMITTED);

        for (Badge b : badgeRepository.findAll()) {
            if (b.getConditionType() == null) continue;   // badge mal configure : ne doit jamais bloquer l'attribution de points
            long value = switch (b.getConditionType()) {
                case RIDES_COMPLETED -> rides;
                case REVIEWS_SUBMITTED -> reviews;
                case POINTS_REACHED -> lifetimePoints;
            };
            if (value >= b.getThreshold()
                    && !userBadgeRepository.existsByAccountIdAndBadgeId(a.getId(), b.getId())) {
                UserBadge ub = new UserBadge();
                ub.setAccount(a);
                ub.setBadge(b);
                userBadgeRepository.save(ub);
            }
        }
    }
}