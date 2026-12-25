package com.finpay.repository;

import com.finpay.entity.WalletKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WalletKeyRepository extends JpaRepository<WalletKey, String> {

    Optional<WalletKey> findByValue(String value);

    List<WalletKey> findByWalletIdOrderByCreatedAt(String walletId);
}
