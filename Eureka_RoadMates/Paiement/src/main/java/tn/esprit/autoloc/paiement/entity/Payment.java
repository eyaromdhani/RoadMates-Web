package tn.esprit.autoloc.paiement.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;

    @Column(name = "booking_id")
    private Long bookingId;

    @Column(name = "ride_id")
    private Long rideId;

    @Column(length = 120)
    private String recipientId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "original_amount", precision = 12, scale = 2)
    private BigDecimal originalAmount;

    @Column(name = "discount_amount", precision = 12, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "platform_fee", precision = 12, scale = 2)
    private BigDecimal platformFee;

    @Column(name = "net_driver_amount", precision = 12, scale = 2)
    private BigDecimal netDriverAmount;

    @Column(name = "refunded_amount", precision = 12, scale = 2)
    private BigDecimal refundedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status = PaymentStatus.COMPLETED;

    @Column(length = 500)
    private String description;

    @Column(name = "failure_reason", length = 300)
    private String failureReason;

    @Column(name = "idempotency_key", unique = true, length = 120)
    private String idempotencyKey;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Payment() { }

    public Payment(Wallet wallet, String recipientId, BigDecimal amount, String description) {
        this.wallet = wallet;
        this.recipientId = recipientId;
        this.amount = amount;
        this.originalAmount = amount;
        this.discountAmount = BigDecimal.ZERO.setScale(2);
        this.description = description;
        this.status = PaymentStatus.COMPLETED;
    }

    public static Payment escrowHold(Wallet wallet, Long bookingId, Long rideId, String driverId,
                                     BigDecimal originalAmount, BigDecimal discountAmount,
                                     BigDecimal chargedAmount, String description, String idempotencyKey) {
        Payment p = new Payment();
        p.wallet = wallet;
        p.bookingId = bookingId;
        p.rideId = rideId;
        p.recipientId = driverId;
        p.originalAmount = originalAmount;
        p.discountAmount = discountAmount;
        p.amount = chargedAmount;
        p.status = PaymentStatus.HELD;
        p.description = description;
        p.idempotencyKey = idempotencyKey;
        p.updatedAt = Instant.now();
        return p;
    }

    public static Payment failedEscrow(Wallet wallet, Long bookingId, Long rideId, String driverId,
                                       BigDecimal attemptedAmount, String failureReason, String idempotencyKey) {
        Payment p = new Payment();
        p.wallet = wallet;
        p.bookingId = bookingId;
        p.rideId = rideId;
        p.recipientId = driverId;
        p.originalAmount = attemptedAmount;
        p.discountAmount = BigDecimal.ZERO.setScale(2);
        p.amount = attemptedAmount;
        p.status = PaymentStatus.FAILED;
        p.failureReason = failureReason;
        p.description = "Failed escrow payment for booking #" + bookingId;
        p.idempotencyKey = idempotencyKey;
        p.updatedAt = Instant.now();
        return p;
    }

    public UUID getId() { return id; }
    public Wallet getWallet() { return wallet; }
    public Long getBookingId() { return bookingId; }
    public Long getRideId() { return rideId; }
    public String getRecipientId() { return recipientId; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getOriginalAmount() { return originalAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public BigDecimal getPlatformFee() { return platformFee; }
    public BigDecimal getNetDriverAmount() { return netDriverAmount; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public PaymentStatus getStatus() { return status; }
    public String getDescription() { return description; }
    public String getFailureReason() { return failureReason; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void updateDetails(String recipientId, String description) {
        this.recipientId = recipientId;
        this.description = description;
        this.updatedAt = Instant.now();
    }

    /** Paiement direct (POST /payments) rattache a sa reservation : fonds bloques jusqu'a la fin du trajet. */
    public void holdForBooking(Long bookingId, Long rideId) {
        this.bookingId = bookingId;
        this.rideId = rideId;
        this.status = PaymentStatus.HELD;
        this.updatedAt = Instant.now();
    }

    public void markReleased(BigDecimal platformFee, BigDecimal netDriverAmount) {
        this.status = PaymentStatus.RELEASED;
        this.platformFee = platformFee;
        this.netDriverAmount = netDriverAmount;
        this.updatedAt = Instant.now();
    }

    public void markRefunded() {
        this.status = PaymentStatus.REFUNDED;
        this.refundedAmount = this.amount;
        this.updatedAt = Instant.now();
    }

    public void markPartiallyRefunded(BigDecimal refundedAmount, BigDecimal platformFee, BigDecimal netDriverAmount) {
        this.status = PaymentStatus.PARTIALLY_REFUNDED;
        this.refundedAmount = refundedAmount;
        this.platformFee = platformFee;
        this.netDriverAmount = netDriverAmount;
        this.updatedAt = Instant.now();
    }
}
