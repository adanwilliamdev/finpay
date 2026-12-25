package com.finpay.controller;

import com.finpay.entity.WalletKey;
import com.finpay.service.WalletKeyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The signed-in user's own keys. */
@RestController
@RequestMapping("/wallet-keys")
@RequiredArgsConstructor
public class WalletKeyController {

    private final WalletKeyService walletKeyService;

    @GetMapping
    public List<WalletKey> list() {
        return walletKeyService.list();
    }

    @PostMapping
    public WalletKey create(@RequestParam WalletKey.Type type) {
        return walletKeyService.create(type);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        walletKeyService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
