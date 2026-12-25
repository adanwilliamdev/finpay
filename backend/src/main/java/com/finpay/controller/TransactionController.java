package com.finpay.controller;

import com.finpay.dto.request.DepositRequest;
import com.finpay.dto.request.TransactionFilter;
import com.finpay.dto.request.TransferRequest;
import com.finpay.dto.request.WithdrawRequest;
import com.finpay.dto.response.BalanceResponse;
import com.finpay.dto.response.TransactionResponse;
import com.finpay.entity.Transaction.TransactionStatus;
import com.finpay.entity.Transaction.TransactionType;
import com.finpay.service.TransactionService;
import com.finpay.service.TransferLimitService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService transactionService;

    /**
     * Money-moving endpoints accept an optional {@code Idempotency-Key} header (max 100 chars).
     * Retrying with the same key and payload returns the original result instead of moving
     * money again; the same key with a different payload returns 422.
     */
    @PostMapping("/deposit")
    public ResponseEntity<TransactionResponse> deposit(
            @Valid @RequestBody DepositRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(transactionService.deposit(request, idempotencyKey, httpRequest));
    }

    @PostMapping("/withdraw")
    public ResponseEntity<TransactionResponse> withdraw(
            @Valid @RequestBody WithdrawRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(transactionService.withdraw(request, idempotencyKey, httpRequest));
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @Valid @RequestBody TransferRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(transactionService.transfer(request, idempotencyKey, httpRequest));
    }

    /**
     * History of a wallet, newest first. Optional filters: {@code type}, {@code status},
     * {@code from} (inclusive) / {@code to} (exclusive) as ISO-8601 instants, and {@code search}
     * (contains, on transaction id and description). The sort order is fixed.
     */
    @GetMapping("/wallet/{walletId}")
    public ResponseEntity<Page<TransactionResponse>> getTransactionsByWallet(
            @PathVariable String walletId,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20) Pageable pageable) {
        TransactionFilter filter = new TransactionFilter(type, status, from, to, search);
        return ResponseEntity.ok(transactionService.getTransactionsByWallet(walletId, filter, pageable));
    }

    @GetMapping("/wallet/{walletId}/balance")
    public ResponseEntity<BalanceResponse> getBalanceSummary(@PathVariable String walletId) {
        return ResponseEntity.ok(transactionService.getBalanceSummary(walletId));
    }

    @GetMapping("/limits")
    public TransferLimitService.Limits limits() {
        return transactionService.transferLimits();
    }

    @GetMapping("/deposit-permission")
    public Map<String, Boolean> depositPermission() {
        return Map.of("allowed", transactionService.canDeposit());
    }

    @PostMapping("/{transactionId}/reversal-request")
    public ResponseEntity<TransactionResponse> requestReversal(@PathVariable String transactionId) {
        return ResponseEntity.ok(transactionService.requestReversal(transactionId));
    }

    @PostMapping("/{transactionId}/reversal-request/approve")
    public ResponseEntity<TransactionResponse> approveReversal(@PathVariable String transactionId,
                                                               HttpServletRequest httpRequest) {
        return ResponseEntity.ok(transactionService.approveReversal(transactionId, httpRequest));
    }

    @PostMapping("/{transactionId}/reversal-request/reject")
    public ResponseEntity<TransactionResponse> rejectReversal(@PathVariable String transactionId) {
        return ResponseEntity.ok(transactionService.rejectReversal(transactionId));
    }

    @PostMapping("/{transactionId}/reverse")
    public ResponseEntity<TransactionResponse> reverseTransaction(
            @PathVariable String transactionId,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(transactionService.reverseTransaction(transactionId, httpRequest));
    }
}