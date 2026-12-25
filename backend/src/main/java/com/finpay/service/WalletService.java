package com.finpay.service;

import com.finpay.dto.response.RecipientResponse;
import com.finpay.dto.response.WalletResponse;
import com.finpay.entity.User;
import com.finpay.entity.Wallet;
import com.finpay.exception.WalletNotFoundException;
import com.finpay.repository.UserRepository;
import com.finpay.repository.WalletRepository;
import com.finpay.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class WalletService {

    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final WalletKeyService walletKeys;

    @Transactional(readOnly = true)
    public WalletResponse getWalletById(String walletId) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));

        String ownerId = wallet.getUser() != null ? wallet.getUser().getId() : null;
        SecurityUtil.checkOwnerOrAdmin(ownerId);

        return convertToResponse(wallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletByUserId(String userId) {
        // Only the owner themselves (or an admin) can look up a wallet by user id
        SecurityUtil.checkOwnerOrAdmin(userId);

        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found for user: " + userId));
        return convertToResponse(wallet);
    }

    /** Recipient confirmation: the first name plus the initials of the others. */
    @Transactional(readOnly = true)
    public RecipientResponse lookupRecipient(String walletNumber) {
        Wallet wallet = walletKeys.resolveWalletId(walletNumber)
                .flatMap(walletRepository::findById)
                .orElseThrow(() -> new WalletNotFoundException("Destination wallet not found: " + walletNumber));
        // Returns the real number: the transfer then goes exactly to the wallet the user confirmed.
        return new RecipientResponse(wallet.getWalletNumber(), maskName(wallet.getUser().getFullName()));
    }

    static String maskName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        StringBuilder masked = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            masked.append(' ').append(Character.toString(parts[i].codePointAt(0))).append('.');
        }
        return masked.toString();
    }

    /**
     * One page of wallets, newest first. The page size is capped by
     * {@code spring.data.web.pageable.max-page-size}; the sort order is fixed and never taken from
     * the client (a free "sort" parameter could order by any column, indexed or not).
     */
    @Transactional(readOnly = true)
    public Page<WalletResponse> getAllWallets(Pageable pageable) {
        Pageable ordered = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return walletRepository.findAllBy(ordered).map(this::convertToResponse);
    }

    @Transactional
    public WalletResponse blockWallet(String walletId) {
        log.info("Blocking wallet: {}", walletId);
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));

        // The transition rules live in the entity (CLOSED is terminal).
        Wallet.WalletStatus previous = wallet.getStatus();
        wallet.block();
        wallet = walletRepository.save(wallet);

        auditService.logAction("BLOCK_WALLET", "Wallet", walletId,
                previous.name(), wallet.getStatus().name(), "Wallet blocked");

        return convertToResponse(wallet);
    }

    @Transactional
    public WalletResponse activateWallet(String walletId) {
        log.info("Activating wallet: {}", walletId);
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));

        Wallet.WalletStatus previous = wallet.getStatus();
        wallet.activate();
        wallet = walletRepository.save(wallet);

        auditService.logAction("ACTIVATE_WALLET", "Wallet", walletId,
                previous.name(), wallet.getStatus().name(), "Wallet activated");

        return convertToResponse(wallet);
    }

    private WalletResponse convertToResponse(Wallet wallet) {
        User user = wallet.getUser();
        return WalletResponse.builder()
                .id(wallet.getId())
                .walletNumber(wallet.getWalletNumber())
                .balance(wallet.getBalance())
                .currency(wallet.getCurrency().name())
                .status(wallet.getStatus().name())
                .userId(user != null ? user.getId() : null)
                .userFullName(user != null ? user.getFullName() : null)
                .createdAt(wallet.getCreatedAt())
                .updatedAt(wallet.getUpdatedAt())
                .build();
    }
}