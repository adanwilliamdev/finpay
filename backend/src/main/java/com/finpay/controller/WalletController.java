package com.finpay.controller;

import com.finpay.dto.response.RecipientResponse;
import com.finpay.dto.response.WalletResponse;
import com.finpay.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    /** Admin only. Paged (?page=0&size=20, size capped at 100), newest wallets first. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<WalletResponse>> getAllWallets(@PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(walletService.getAllWallets(pageable));
    }

    /** Who owns a wallet number (masked), shown before a transfer. Rate limited per user. */
    @GetMapping("/lookup")
    public ResponseEntity<RecipientResponse> lookupRecipient(@RequestParam String number) {
        return ResponseEntity.ok(walletService.lookupRecipient(number));
    }

    @GetMapping("/{walletId}")
    public ResponseEntity<WalletResponse> getWalletById(@PathVariable String walletId) {
        return ResponseEntity.ok(walletService.getWalletById(walletId));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<WalletResponse> getWalletByUserId(@PathVariable String userId) {
        return ResponseEntity.ok(walletService.getWalletByUserId(userId));
    }

    @PostMapping("/{walletId}/block")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<WalletResponse> blockWallet(@PathVariable String walletId) {
        return ResponseEntity.ok(walletService.blockWallet(walletId));
    }

    @PostMapping("/{walletId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<WalletResponse> activateWallet(@PathVariable String walletId) {
        return ResponseEntity.ok(walletService.activateWallet(walletId));
    }
}