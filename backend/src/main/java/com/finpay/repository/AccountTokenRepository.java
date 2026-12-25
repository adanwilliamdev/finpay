package com.finpay.repository;

import com.finpay.entity.AccountToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.Optional;

public interface AccountTokenRepository extends JpaRepository<AccountToken, String> {

    /** Row lock: two requests with the same link cannot both use it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AccountToken> findByTokenHash(String tokenHash);

    boolean existsByUserIdAndTypeAndCreatedAtAfter(String userId, AccountToken.Type type, Instant since);

    void deleteByUserIdAndType(String userId, AccountToken.Type type);
}
