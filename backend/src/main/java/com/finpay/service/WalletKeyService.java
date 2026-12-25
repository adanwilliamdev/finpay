package com.finpay.service;

import com.finpay.entity.User;
import com.finpay.entity.Wallet;
import com.finpay.entity.WalletKey;
import com.finpay.exception.WalletNotFoundException;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletKeyRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Pix-style aliases for a wallet: the owner's e-mail, CPF/CNPJ or a random key. */
@Service
@RequiredArgsConstructor
public class WalletKeyService {

    private static final int MAX_RANDOM_KEYS = 5;

    private final WalletKeyRepository keys;
    private final WalletRepository wallets;
    private final UserRepository users;

    /** Accepts a wallet number or any key. */
    @Transactional(readOnly = true)
    public Optional<String> resolveWalletId(String input) {
        String value = input.trim();
        return wallets.findIdByWalletNumber(value)
                .or(() -> keys.findByValue(normalize(value)).map(WalletKey::getWalletId));
    }

    static String normalize(String input) {
        String value = input.trim();
        if (value.matches("[0-9./\\- ]+")) {
            return value.replaceAll("[^0-9]", "");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<WalletKey> list() {
        return keys.findByWalletIdOrderByCreatedAt(ownWallet().getId());
    }

    /** The value is never taken from the client: a user can only register their OWN data. */
    @Transactional
    public WalletKey create(WalletKey.Type type) {
        Wallet wallet = ownWallet();
        User user = users.findById(SecurityUtil.getCurrentUserId()).orElseThrow();
        List<WalletKey> existing = keys.findByWalletIdOrderByCreatedAt(wallet.getId());
        long sameType = existing.stream().filter(k -> k.getType() == type).count();
        if (sameType >= (type == WalletKey.Type.RANDOM ? MAX_RANDOM_KEYS : 1)) {
            throw new IllegalStateException("Limite de chaves deste tipo atingido");
        }
        String value = switch (type) {
            case EMAIL -> {
                if (!user.isEmailVerified()) {
                    throw new IllegalStateException("Confirme seu e-mail antes de usá-lo como chave");
                }
                yield user.getEmail().toLowerCase(Locale.ROOT);
            }
            case DOCUMENT -> {
                if (user.getDocumentNumber() == null) {
                    throw new IllegalStateException("Sua conta não tem CPF/CNPJ cadastrado");
                }
                yield user.getDocumentNumber();
            }
            case RANDOM -> UUID.randomUUID().toString();
        };
        return keys.save(WalletKey.builder().walletId(wallet.getId()).type(type).value(value).build());
    }

    @Transactional
    public void delete(String id) {
        String walletId = ownWallet().getId();
        WalletKey key = keys.findById(id)
                .filter(k -> k.getWalletId().equals(walletId))
                .orElseThrow(() -> new WalletNotFoundException("Key not found"));
        keys.delete(key);
    }

    private Wallet ownWallet() {
        return wallets.findByUserId(SecurityUtil.getCurrentUserId())
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));
    }
}
