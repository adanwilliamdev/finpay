package com.finpay.repository;

import com.finpay.entity.Wallet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, String> {

    /**
     * A page of wallets with their owners fetched in the same query (the response shows the
     * owner's name, which would otherwise cost one extra query per wallet).
     */
    @EntityGraph(attributePaths = "user")
    Page<Wallet> findAllBy(Pageable pageable);

    Optional<Wallet> findByWalletNumber(String walletNumber);

    Optional<Wallet> findByUserId(String userId);

    /**
     * Resolves a wallet number to its ID WITHOUT loading the entity. Loading it before the row is
     * locked would leave a managed instance with a stale {@code version} in the persistence
     * context: the later {@link #findByIdWithLock} returns that same instance (Hibernate never
     * overwrites a managed entity's state with a re-read row), so the UPDATE would fail with an
     * optimistic-locking error under concurrency.
     */
    @Query("SELECT w.id FROM Wallet w WHERE w.walletNumber = :walletNumber")
    Optional<String> findIdByWalletNumber(@Param("walletNumber") String walletNumber);

    @Query("SELECT u.fullName FROM Wallet w JOIN w.user u WHERE w.walletNumber = :walletNumber")
    Optional<String> findOwnerNameByWalletNumber(@Param("walletNumber") String walletNumber);

    boolean existsByWalletNumber(String walletNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.id = :id")
    Optional<Wallet> findByIdWithLock(@Param("id") String id);
}