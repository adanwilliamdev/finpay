package com.finpay.repository;

import com.finpay.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String> {

    // E-mails are case-insensitive: "A@x.com" and "a@x.com" are the same account. Matches the
    // unique index on lower(email) created in V10.
    @Query("SELECT u FROM User u WHERE lower(u.email) = lower(:email)")
    Optional<User> findByEmail(@Param("email") String email);

    /** Same lookup, but takes a row lock (SELECT ... FOR UPDATE). Used to count failed logins safely. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE lower(u.email) = lower(:email)")
    Optional<User> findByEmailForUpdate(@Param("email") String email);

    @Query("SELECT COUNT(u) > 0 FROM User u WHERE lower(u.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    boolean existsByDocumentNumber(String documentNumber);

    @Query("SELECT u FROM User u JOIN FETCH u.wallet WHERE lower(u.email) = lower(:email)")
    Optional<User> findByEmailWithWallet(@Param("email") String email);
}