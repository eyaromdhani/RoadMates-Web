package tn.esprit.autoloc.paiement.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.autoloc.paiement.entity.Payment;
import tn.esprit.autoloc.paiement.entity.Wallet;
import tn.esprit.autoloc.paiement.repository.PaymentRepository;
import tn.esprit.autoloc.paiement.repository.WalletRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Enregistre un paiement FAILED dans une transaction autonome (REQUIRES_NEW) afin que
 * la trace d'audit survive au rollback HTTP 402 Payment Required.
 */
@Service
public class FailedPaymentAuditService {

    private final WalletRepository wallets;
    private final PaymentRepository payments;

    public FailedPaymentAuditService(WalletRepository wallets, PaymentRepository payments) {
        this.wallets = wallets;
        this.payments = payments;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Payment recordFailedEscrow(String ownerId, Long bookingId, Long rideId, String driverId,
                                      BigDecimal attemptedAmount, String reason, String idempotencyKey) {
        Wallet wallet = wallets.findByOwnerId(ownerId.trim()).orElse(null);
        if (wallet == null) {
            return null;
        }
        String failedKey = idempotencyKey == null ? null : "failed-" + idempotencyKey;
        Payment failed = Payment.failedEscrow(
                wallet,
                bookingId,
                rideId,
                driverId,
                attemptedAmount.setScale(2, RoundingMode.HALF_UP),
                reason,
                failedKey
        );
        return payments.save(failed);
    }
}
