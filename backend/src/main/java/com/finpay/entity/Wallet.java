package com.finpay.entity;

import com.finpay.exception.InsufficientBalanceException;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "wallets")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false, unique = true)
    private String walletNumber;

    @Column(nullable = false, precision = 19, scale = 2)
    @Builder.Default
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private Currency currency = Currency.BRL;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private WalletStatus status = WalletStatus.ACTIVE;

    @Version
    private Long version;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @CreatedDate
    @Column(updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    /**
     * Wallet lifecycle: {@code ACTIVE <-> BLOCKED}, and {@code CLOSED} is terminal (nothing may
     * leave it, so a closed wallet can never be blocked or reactivated by mistake).
     * Nothing creates CLOSED wallets yet; the state is already honoured by reversals.
     */
    public enum WalletStatus {
        ACTIVE, BLOCKED, CLOSED
    }

    /** ACTIVE -> BLOCKED. @throws IllegalStateException from any other status. */
    public void block() {
        if (status == WalletStatus.BLOCKED) {
            throw new IllegalStateException("Wallet is already blocked");
        }
        if (status == WalletStatus.CLOSED) {
            throw new IllegalStateException("A closed wallet cannot be blocked");
        }
        this.status = WalletStatus.BLOCKED;
    }

    /** BLOCKED -> ACTIVE. @throws IllegalStateException from any other status. */
    public void activate() {
        if (status == WalletStatus.ACTIVE) {
            throw new IllegalStateException("Wallet is already active");
        }
        if (status == WalletStatus.CLOSED) {
            throw new IllegalStateException("A closed wallet cannot be reactivated");
        }
        this.status = WalletStatus.ACTIVE;
    }

    public void credit(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        this.balance = this.balance.add(amount);
    }

    public void debit(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        if (this.balance.compareTo(amount) < 0) {
            throw new InsufficientBalanceException("Insufficient balance");
        }
        this.balance = this.balance.subtract(amount);
    }

    /**
     * Identity-based equality. {@code @Data} would include every field (and, through the
     * User <-> Wallet association, recurse forever in hashCode/toString).
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Wallet other)) {
            return false;
        }
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
