package tn.esprit.autoloc.paiement.service;

import tn.esprit.autoloc.paiement.dto.AmountRequest;
import tn.esprit.autoloc.paiement.dto.CreateWalletRequest;
import tn.esprit.autoloc.paiement.entity.Wallet;
import tn.esprit.autoloc.paiement.entity.WalletTransaction;
import tn.esprit.autoloc.paiement.entity.WalletTransactionType;
import tn.esprit.autoloc.paiement.repository.WalletRepository;
import tn.esprit.autoloc.paiement.repository.WalletTransactionRepository;
import tn.esprit.autoloc.paiement.repository.PaymentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class WalletService {
    private final WalletRepository wallets;
    private final WalletTransactionRepository transactions;
    private final PaymentRepository payments;
    private final BigDecimal dailyTopupLimit;

    public WalletService(WalletRepository wallets, WalletTransactionRepository transactions,
                         PaymentRepository payments,
                         @Value("${paiement.topup.daily-limit:1000}") BigDecimal dailyTopupLimit) {
        this.wallets = wallets;
        this.transactions = transactions;
        this.payments = payments;
        this.dailyTopupLimit = dailyTopupLimit;
    }

    @Transactional
    public Wallet create(CreateWalletRequest request) {
        String ownerId = request.ownerId().trim();
        if (wallets.findByOwnerId(ownerId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A wallet already exists for this owner");
        }
        BigDecimal initialBalance = request.initialBalance() == null ? BigDecimal.ZERO : request.initialBalance();
        Wallet wallet = wallets.save(new Wallet(ownerId, initialBalance.setScale(2, RoundingMode.HALF_UP)));
        if (initialBalance.signum() > 0) {
            transactions.save(new WalletTransaction(wallet, null, WalletTransactionType.CREDIT,
                    initialBalance.setScale(2, RoundingMode.HALF_UP), "Initial wallet balance"));
        }
        return wallet;
    }

    @Transactional(readOnly = true)
    public Wallet getByOwner(String ownerId) {
        return wallets.findByOwnerId(ownerId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
    }

    /**
     * Recupere ou cree automatiquement un portefeuille (verrouille en ecriture) afin qu'un
     * versement conducteur ou un credit recompense fidelite n'echoue jamais faute de portefeuille.
     */
    @Transactional
    public Wallet getOrCreateForUpdate(String ownerId) {
        String normalized = ownerId.trim();
        return wallets.findByOwnerIdForUpdate(normalized)
                .orElseGet(() -> wallets.saveAndFlush(new Wallet(normalized, BigDecimal.ZERO.setScale(2))));
    }

    @Transactional
    public Wallet deposit(String ownerId, AmountRequest request) {
        String normalized = ownerId.trim();
        Wallet wallet = wallets.findByOwnerIdForUpdate(normalized)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));

        BigDecimal depositAmount = request.amount().setScale(2, RoundingMode.HALF_UP);
        Instant since24h = Instant.now().minus(24, ChronoUnit.HOURS);
        BigDecimal recentDeposits = transactions.sumAmountByOwnerIdAndTypeSince(
                normalized, WalletTransactionType.CREDIT, since24h);
        if (recentDeposits.add(depositAmount).compareTo(dailyTopupLimit) > 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Daily deposit limit of " + dailyTopupLimit + " TND exceeded");
        }

        wallet.setBalance(wallet.getBalance().add(depositAmount).setScale(2, RoundingMode.HALF_UP));
        transactions.save(new WalletTransaction(wallet, null, WalletTransactionType.CREDIT,
                depositAmount, request.description() == null ? "Wallet deposit" : request.description()));
        return wallet;
    }

    @Transactional
    public void deleteEmptyWallet(String ownerId) {
        Wallet wallet = wallets.findByOwnerIdForUpdate(ownerId.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Wallet not found"));
        if (transactions.existsByWalletOwnerId(ownerId.trim()) || payments.existsByWalletOwnerId(ownerId.trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A wallet with financial history cannot be deleted");
        }
        wallets.delete(wallet);
    }

    /** Cree le portefeuille dans sa propre transaction : visible par les autres services, aucun verrou conserve. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void ensureExists(String ownerId) {
        getOrCreateForUpdate(ownerId);
    }
}
