package com.finpay.service;

import com.finpay.dto.request.DepositRequest;
import com.finpay.dto.request.TransactionFilter;
import com.finpay.dto.request.TransferRequest;
import com.finpay.dto.request.WithdrawRequest;
import com.finpay.dto.response.BalanceResponse;
import com.finpay.dto.response.TransactionResponse;
import com.finpay.entity.Notification;
import com.finpay.entity.ReversalRequest;
import com.finpay.entity.Transaction;
import com.finpay.entity.Transaction.TransactionStatus;
import com.finpay.entity.Transaction.TransactionType;
import com.finpay.entity.Wallet;
import com.finpay.exception.CurrencyMismatchException;
import com.finpay.exception.InsufficientBalanceException;
import com.finpay.exception.ReversalNotAllowedException;
import com.finpay.exception.TransactionNotFoundException;
import com.finpay.exception.WalletNotFoundException;
import com.finpay.observability.FinpayMetrics;
import com.finpay.repository.ReversalRequestRepository;
import com.finpay.repository.TransactionRepository;
import com.finpay.repository.TransactionSpecifications;
import com.finpay.repository.WalletRepository;
import com.finpay.security.SecurityUtil;
import com.finpay.util.RequestUtil;
import io.micrometer.core.instrument.Timer;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Slf4j
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final ReversalRequestRepository reversalRequestRepository;
    private final AuditService auditService;
    private final IdempotencyService idempotencyService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final FinpayMetrics metrics;
    private final TransferLimitService transferLimits;
    private final WalletKeyService walletKeys;
    private final NotificationService notificationService;

    /** How long after a transfer/withdrawal its sender may still reverse it without an admin. */
    @Value("${finpay.reversal.user-window-minutes:30}")
    private long reversalUserWindowMinutes;

    /**
     * Whether an ordinary user may credit their own wallet. There is no payment gateway behind a
     * deposit, so allowing it means anyone can mint money: off by default, admins only.
     */
    @Value("${finpay.deposit.self-service-enabled:false}")
    private boolean selfServiceDepositEnabled;

    // ------------------------------------------------------------------------------------
    // Deposit / withdrawal / transfer
    //
    // These methods are intentionally NOT @Transactional. The money movement runs inside
    // a programmatic transaction (TransactionTemplate); when a business rule rejects the
    // operation that transaction rolls back and ONLY THEN is the rejection written to the
    // AUDIT TRAIL (never to the ledger), in a fresh transaction. Writing it inside the failing
    // transaction would be rolled back with it, and writing it with REQUIRES_NEW from inside
    // would risk a self-deadlock against the wallet rows the outer transaction holds FOR UPDATE.
    // Consequence: callers must not wrap these methods in their own transaction.
    // ------------------------------------------------------------------------------------

    public TransactionResponse deposit(DepositRequest request, HttpServletRequest httpRequest) {
        return deposit(request, null, httpRequest);
    }

    public TransactionResponse deposit(DepositRequest request, String idempotencyKey, HttpServletRequest httpRequest) {
        // Checked before anything else: no wallet lock, no idempotency record, no rejection audit entry
        // for a caller who was never allowed to deposit in the first place.
        requireDepositPermission();
        log.info("Processing deposit of {} to wallet: {}", request.getAmount(), request.getWalletId());
        String hash = IdempotencyService.hash("DEPOSIT", request.getWalletId(),
                canonical(request.getAmount()), nullToEmpty(request.getDescription()));
        return executeMoneyMovement(TransactionType.DEPOSIT, idempotencyService.normalize(idempotencyKey), hash,
                () -> doDeposit(request, httpRequest));
    }

    public TransactionResponse withdraw(WithdrawRequest request, HttpServletRequest httpRequest) {
        return withdraw(request, null, httpRequest);
    }

    public TransactionResponse withdraw(WithdrawRequest request, String idempotencyKey, HttpServletRequest httpRequest) {
        log.info("Processing withdrawal of {} from wallet: {}", request.getAmount(), request.getWalletId());
        String hash = IdempotencyService.hash("WITHDRAWAL", request.getWalletId(),
                canonical(request.getAmount()), nullToEmpty(request.getDescription()));
        return executeMoneyMovement(TransactionType.WITHDRAWAL, idempotencyService.normalize(idempotencyKey), hash,
                () -> doWithdraw(request, httpRequest));
    }

    public TransactionResponse transfer(TransferRequest request, HttpServletRequest httpRequest) {
        return transfer(request, null, httpRequest);
    }

    public TransactionResponse transfer(TransferRequest request, String idempotencyKey, HttpServletRequest httpRequest) {
        log.info("Processing transfer of {} from wallet {} to wallet {}",
                request.getAmount(), request.getSourceWalletId(), request.getDestinationWalletId());
        String hash = IdempotencyService.hash("TRANSFER", request.getSourceWalletId(),
                request.getDestinationWalletId(), canonical(request.getAmount()),
                nullToEmpty(request.getDescription()));
        return executeMoneyMovement(TransactionType.TRANSFER, idempotencyService.normalize(idempotencyKey), hash,
                () -> doTransfer(request, httpRequest));
    }

    /**
     * Runs a money movement in its own database transaction and, when the client sent an
     * Idempotency-Key, makes the movement exactly-once:
     * <ul>
     *   <li>a known key + same payload returns the stored result without moving anything;</li>
     *   <li>the key is stored INSIDE the money-moving transaction, so "moved" and "remembered"
     *       commit or roll back together;</li>
     *   <li>two simultaneous requests with the same key serialize on the wallet lock, the loser
     *       then hits the unique constraint, rolls back, and returns the winner's result.</li>
     * </ul>
     */
    private TransactionResponse executeMoneyMovement(TransactionType type, String key, String requestHash,
                                                     Supplier<TransactionResponse> operation) {
        Timer.Sample sample = metrics.startTimer();
        String outcome = FinpayMetrics.OUTCOME_ERROR;
        try {
            if (key != null) {
                Optional<TransactionResponse> replay = findReplay(key, requestHash);
                if (replay.isPresent()) {
                    log.info("Idempotent replay for key {}: returning stored result", key);
                    outcome = FinpayMetrics.OUTCOME_REPLAYED;
                    return replay.get();
                }
            }

            try {
                TransactionResponse response = transactionTemplate.execute(status -> {
                    TransactionResponse created = operation.get();
                    if (key != null) {
                        idempotencyService.remember(key, requestHash, created.getId());
                    }
                    return created;
                });
                // Counted after the commit: a movement that rolled back must not show up as completed.
                outcome = FinpayMetrics.OUTCOME_COMPLETED;
                metrics.transactionCompleted(type.name());
                return response;
            } catch (RejectedOperationException rejected) {
                // A concurrent duplicate may have succeeded first and changed the balance under us:
                // the client must then see that success, not an "insufficient balance" error.
                if (key != null) {
                    Optional<TransactionResponse> replay = findReplay(key, requestHash);
                    if (replay.isPresent()) {
                        outcome = FinpayMetrics.OUTCOME_REPLAYED;
                        return replay.get();
                    }
                }
                outcome = FinpayMetrics.OUTCOME_REJECTED;
                metrics.transactionRejected(type.name(), FinpayMetrics.rejectionReason(rejected.getReason()));
                recordRejection(rejected);
                throw rejected.getReason();
            } catch (DataIntegrityViolationException duplicate) {
                // Lost the race on the idempotency unique constraint: our movement was rolled back.
                if (key != null) {
                    Optional<TransactionResponse> replay = findReplay(key, requestHash);
                    if (replay.isPresent()) {
                        outcome = FinpayMetrics.OUTCOME_REPLAYED;
                        return replay.get();
                    }
                }
                throw duplicate;
            }
        } finally {
            metrics.stopMoneyTimer(sample, type.name(), outcome);
        }
    }

    private Optional<TransactionResponse> findReplay(String key, String requestHash) {
        return transactionTemplate.execute(status ->
                idempotencyService.findCompletedTransactionId(key, requestHash)
                        .flatMap(transactionRepository::findById)
                        .map(this::convertToResponse));
    }

    private static String canonical(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private void requireDepositPermission() {
        if (!selfServiceDepositEnabled && !SecurityUtil.isAdmin()) {
            throw new AccessDeniedException("Deposits are restricted to administrators");
        }
    }

    private TransactionResponse doDeposit(DepositRequest request, HttpServletRequest httpRequest) {
        Wallet wallet = walletRepository.findByIdWithLock(request.getWalletId())
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + request.getWalletId()));

        // A user may only deposit into their own wallet (admins may deposit into any wallet)
        SecurityUtil.checkOwnerOrAdmin(ownerId(wallet));

        if (wallet.getStatus() != Wallet.WalletStatus.ACTIVE) {
            throw new RejectedOperationException(new IllegalStateException("Wallet is not active"),
                    TransactionType.DEPOSIT, request.getAmount(), request.getDescription(),
                    null, wallet.getId());
        }

        BigDecimal balanceBefore = wallet.getBalance();
        wallet.credit(request.getAmount());
        wallet = walletRepository.save(wallet);

        Transaction transaction = Transaction.builder()
                .transactionId(generateTransactionId())
                .amount(request.getAmount())
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.COMPLETED)
                .description(request.getDescription() != null ? request.getDescription() : "Deposit")
                .currency(wallet.getCurrency())
                .destinationWallet(wallet)
                .balanceBefore(balanceBefore)
                .balanceAfter(wallet.getBalance())
                .ipAddress(RequestUtil.getClientIp(httpRequest))
                .userAgent(RequestUtil.getUserAgent(httpRequest))
                .build();

        transaction = transactionRepository.save(transaction);

        auditService.logAction("DEPOSIT", "Transaction", transaction.getId(),
                null, transaction.getAmount().toString(), "Deposit completed");

        log.info("Deposit completed successfully. Transaction ID: {}", transaction.getId());

        return convertToResponse(transaction);
    }

    private TransactionResponse doTransfer(TransferRequest request, HttpServletRequest httpRequest) {
        // The client submits the destination as a human-facing wallet NUMBER
        // (e.g. "WPA9BA548D"), not the internal wallet ID/UUID - the sender has no way
        // of knowing the recipient's internal ID. Resolve it to the real wallet ID
        // up front so the locking logic below (which operates on IDs) works correctly.
        String sourceId = request.getSourceWalletId();
        // IDs only: the wallet entities must first be loaded by lockWallets(), under the row lock.
        String destinationId = walletKeys.resolveWalletId(request.getDestinationWalletId())
                .orElseThrow(() -> new WalletNotFoundException(
                        "Destination wallet not found: " + request.getDestinationWalletId()));

        if (sourceId.equals(destinationId)) {
            throw new IllegalArgumentException("Cannot transfer to the same wallet");
        }

        Map<String, Wallet> locked = lockWallets(List.of(sourceId, destinationId));
        Wallet sourceWallet = locked.get(sourceId);
        Wallet destinationWallet = locked.get(destinationId);

        // Only the owner of the source wallet (or an admin) can move money out of it.
        // No ownership check on the destination wallet: transferring TO another person's
        // wallet is the whole point of a peer-to-peer transfer.
        // This runs BEFORE the business checks below on purpose: a rejected attempt is
        // recorded on the source wallet, so only its owner may be able to trigger that.
        SecurityUtil.checkOwnerOrAdmin(ownerId(sourceWallet));

        BigDecimal sourceBalanceBefore = sourceWallet.getBalance();

        try {
            requireActive(sourceWallet, "Source wallet is not active");
            requireActive(destinationWallet, "Destination wallet is not active");
            if (sourceWallet.getCurrency() != destinationWallet.getCurrency()) {
                throw new CurrencyMismatchException(
                        "Cannot transfer between wallets with different currencies: " +
                                sourceWallet.getCurrency() + " -> " + destinationWallet.getCurrency());
            }
            transferLimits.check(sourceId, request.getAmount());
            sourceWallet.debit(request.getAmount());
        } catch (InsufficientBalanceException | CurrencyMismatchException | IllegalStateException e) {
            throw new RejectedOperationException(e, TransactionType.TRANSFER, request.getAmount(),
                    request.getDescription(), sourceId, destinationId);
        }

        sourceWallet = walletRepository.save(sourceWallet);

        destinationWallet.credit(request.getAmount());
        destinationWallet = walletRepository.save(destinationWallet);

        Transaction transaction = Transaction.builder()
                .transactionId(generateTransactionId())
                .amount(request.getAmount())
                .type(TransactionType.TRANSFER)
                .status(TransactionStatus.COMPLETED)
                .description(request.getDescription() != null ? request.getDescription() : "Transfer")
                .currency(sourceWallet.getCurrency())
                .sourceWallet(sourceWallet)
                .destinationWallet(destinationWallet)
                .balanceBefore(sourceBalanceBefore)
                .balanceAfter(sourceWallet.getBalance())
                .ipAddress(RequestUtil.getClientIp(httpRequest))
                .userAgent(RequestUtil.getUserAgent(httpRequest))
                .build();

        transaction = transactionRepository.save(transaction);

        auditService.logAction("TRANSFER", "Transaction", transaction.getId(),
                null, transaction.getAmount().toString(),
                String.format("Transfer from %s to %s", sourceWallet.getId(), destinationWallet.getId()));

        notificationService.notify(destinationWallet, Notification.Type.TRANSFER_RECEIVED,
                transaction.getAmount(), sourceWallet);

        log.info("Transfer completed successfully. Transaction ID: {}", transaction.getId());

        return convertToResponse(transaction);
    }

    private TransactionResponse doWithdraw(WithdrawRequest request, HttpServletRequest httpRequest) {
        Wallet wallet = walletRepository.findByIdWithLock(request.getWalletId())
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + request.getWalletId()));

        // Only the owner (or an admin) can take money out of a wallet.
        SecurityUtil.checkOwnerOrAdmin(ownerId(wallet));

        BigDecimal balanceBefore = wallet.getBalance();

        try {
            requireActive(wallet, "Wallet is not active");
            wallet.debit(request.getAmount());
        } catch (InsufficientBalanceException | IllegalStateException e) {
            throw new RejectedOperationException(e, TransactionType.WITHDRAWAL, request.getAmount(),
                    request.getDescription(), wallet.getId(), null);
        }

        wallet = walletRepository.save(wallet);

        Transaction transaction = Transaction.builder()
                .transactionId(generateTransactionId())
                .amount(request.getAmount())
                .type(TransactionType.WITHDRAWAL)
                .status(TransactionStatus.COMPLETED)
                .description(request.getDescription() != null ? request.getDescription() : "Withdrawal")
                .currency(wallet.getCurrency())
                .sourceWallet(wallet)
                .balanceBefore(balanceBefore)
                .balanceAfter(wallet.getBalance())
                .ipAddress(RequestUtil.getClientIp(httpRequest))
                .userAgent(RequestUtil.getUserAgent(httpRequest))
                .build();

        transaction = transactionRepository.save(transaction);

        auditService.logAction("WITHDRAWAL", "Transaction", transaction.getId(),
                null, transaction.getAmount().toString(), "Withdrawal completed");

        log.info("Withdrawal completed successfully. Transaction ID: {}", transaction.getId());

        return convertToResponse(transaction);
    }

    /**
     * Writes an audit entry ({@code DEPOSIT_FAILED}, {@code WITHDRAWAL_FAILED} or
     * {@code TRANSFER_FAILED}) for an attempt rejected by a business rule. Runs after the failed
     * transaction has rolled back. Never throws: the caller is about to rethrow the real business
     * exception and that one must not be masked.
     * <p>
     * A rejection is deliberately NOT a ledger row: nothing moved, and a script hammering the
     * API with overdrafts would otherwise fill the transactions table and every user's history
     * with noise. The audit trail keeps what an investigation needs (who, when, from where, which
     * wallets, how much, why); the actor, IP and user agent come from the current request.
     */
    private void recordRejection(RejectedOperationException rejected) {
        try {
            String walletId = rejected.sourceWalletId != null
                    ? rejected.sourceWalletId : rejected.destinationWalletId;
            if (walletId == null) {
                return;
            }
            transactionTemplate.executeWithoutResult(status ->
                    auditService.logAction(rejected.type.name() + "_FAILED", "Wallet", walletId,
                            null, rejectionDetails(rejected), rejected.getReason().getMessage()));
        } catch (RuntimeException e) {
            log.error("Could not record rejected {} attempt (original failure: {})",
                    rejected.type, rejected.getReason().getMessage(), e);
        }
    }

    private static String rejectionDetails(RejectedOperationException rejected) {
        String description = rejected.description;
        if (description != null && description.length() > 500) {
            description = description.substring(0, 500);
        }
        return String.format("amount=%s; source=%s; destination=%s; reason=%s%s",
                rejected.amount, rejected.sourceWalletId, rejected.destinationWalletId,
                rejected.getReason().getMessage(),
                description != null && !description.isBlank() ? "; description=" + description : "");
    }

    /** Transfer limits in force now for the signed-in user. */
    @Transactional(readOnly = true)
    public TransferLimitService.Limits transferLimits() {
        Wallet wallet = walletRepository.findByUserId(SecurityUtil.getCurrentUserId())
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found"));
        return transferLimits.current(wallet.getId());
    }

    /** Whether the signed-in user may use the deposit endpoint, so the UI can hide the option. */
    public boolean canDeposit() {
        return selfServiceDepositEnabled || SecurityUtil.isAdmin();
    }

    // ------------------------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getTransactionsByWallet(String walletId, TransactionFilter filter,
                                                             Pageable pageable) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));
        SecurityUtil.checkOwnerOrAdmin(ownerId(wallet));

        // The order is fixed (newest first, id as tie-breaker) and never taken from the client:
        // a free "sort" parameter would let callers order by any column, including unindexed ones.
        Pageable ordered = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));

        TransactionFilter effective = filter != null ? filter : TransactionFilter.none();
        Page<Transaction> history = transactionRepository.findAll(
                TransactionSpecifications.visibleInHistoryOf(walletId)
                        .and(TransactionSpecifications.matching(effective)),
                ordered);
        Map<String, String> requests = reversalStatuses(history.getContent());
        return history.map(t -> convertToResponse(t, requests.get(t.getId())));
    }

    /** One query for a whole page, instead of one per row. */
    private Map<String, String> reversalStatuses(List<Transaction> transactions) {
        if (transactions.isEmpty()) {
            return Map.of();
        }
        return reversalRequestRepository
                .findByTransactionIdIn(transactions.stream().map(Transaction::getId).toList())
                .stream()
                .collect(Collectors.toMap(ReversalRequest::getTransactionId, r -> r.getStatus().name()));
    }

    @Transactional(readOnly = true)
    public BalanceResponse getBalanceSummary(String walletId) {
        log.info("Getting balance summary for wallet: {}", walletId);

        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + walletId));

        SecurityUtil.checkOwnerOrAdmin(ownerId(wallet));

        // Aggregates are computed by the database (SUM) instead of loading every
        // transaction into memory. Only COMPLETED rows are summed, so reversed and failed
        // operations are excluded and: balance = deposits - withdrawals - out + in.
        BigDecimal totalDeposits = orZero(transactionRepository.sumDepositsByWallet(walletId));
        BigDecimal totalWithdrawals = orZero(transactionRepository.sumWithdrawalsByWallet(walletId));
        BigDecimal transfersOut = orZero(transactionRepository.sumTransfersSentByWallet(walletId));
        BigDecimal transfersIn = orZero(transactionRepository.sumTransfersReceivedByWallet(walletId));

        // One paged query yields both the 10 latest entries and the total count
        // (Spring Data issues the COUNT itself only when the page is full).
        Page<Transaction> recent = transactionRepository.findByWalletId(walletId, PageRequest.of(0, 10));

        Map<String, String> requests = reversalStatuses(recent.getContent());

        return BalanceResponse.builder()
                .totalBalance(wallet.getBalance())
                .totalDeposits(totalDeposits)
                .totalWithdrawals(totalWithdrawals)
                .totalTransfersOut(transfersOut)
                .totalTransfersIn(transfersIn)
                .recentTransactions(recent.getContent().stream()
                        .map(t -> convertToResponse(t, requests.get(t.getId())))
                        .collect(Collectors.toList()))
                .totalTransactions(recent.getTotalElements())
                .build();
    }

    // ------------------------------------------------------------------------------------
    // Reversal
    // ------------------------------------------------------------------------------------

    /**
     * Reverses a COMPLETED deposit / transfer / withdrawal by moving the money back.
     * <p>
     * Who may reverse:
     * <ul>
     *   <li>ADMIN: any reversible transaction;</li>
     *   <li>the owner of a withdrawal, within {@code finpay.reversal.user-window-minutes};</li>
     *   <li>nobody else. A TRANSFER is never undone by its sender alone: see
     *       {@link #requestReversal} and {@link #approveReversal}.</li>
     * </ul>
     * Concurrency: the transaction row and every wallet involved are locked before anything is
     * read or changed. Wallets are locked in ID order (same as transfers) so reversals and
     * transfers can never deadlock against each other, and two simultaneous reversals of the
     * same transaction are serialized - the second sees REVERSED and is rejected.
     */
    @Transactional
    public TransactionResponse reverseTransaction(String transactionId, HttpServletRequest httpRequest) {
        Timer.Sample sample = metrics.startTimer();
        String outcome = FinpayMetrics.OUTCOME_ERROR;
        try {
            TransactionResponse response = doReverseTransaction(transactionId, httpRequest);
            outcome = FinpayMetrics.OUTCOME_COMPLETED;
            // This method runs inside the caller-managed transaction, so count once it has committed.
            afterCommit(() -> metrics.transactionCompleted("REVERSAL"));
            return response;
        } catch (ReversalNotAllowedException rejected) {
            outcome = FinpayMetrics.OUTCOME_REJECTED;
            metrics.transactionRejected("REVERSAL", FinpayMetrics.REASON_REVERSAL_NOT_ALLOWED);
            throw rejected;
        } finally {
            // Measures the work, not the commit itself (which happens after this method returns).
            metrics.stopMoneyTimer(sample, "REVERSAL", outcome);
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private TransactionResponse doReverseTransaction(String transactionId, HttpServletRequest httpRequest) {
        log.info("Reversing transaction: {}", transactionId);

        Transaction original = lockTransaction(transactionId);
        Map<String, Wallet> locked = lockWalletsOf(original);

        authorizeReversal(original, sourceOf(original, locked));

        TransactionResponse response = applyReversal(original, locked, httpRequest);
        // An admin reversing directly also settles a request that was still waiting.
        reversalRequestRepository.findByTransactionId(transactionId)
                .filter(r -> r.getStatus() == ReversalRequest.Status.PENDING)
                .ifPresent(r -> resolve(r, ReversalRequest.Status.APPROVED));
        return response;
    }

    /** The sender of a transfer asks for it to be undone. Nothing moves until it is approved. */
    @Transactional
    public TransactionResponse requestReversal(String transactionId) {
        Transaction original = lockTransaction(transactionId);
        Wallet source = original.getSourceWallet();

        if (source == null || !Objects.equals(ownerId(source), SecurityUtil.getCurrentUserId())) {
            throw new AccessDeniedException("Only the sender can ask to reverse this transaction");
        }
        if (original.getType() != TransactionType.TRANSFER) {
            throw new ReversalNotAllowedException("Only transfers can have a reversal requested");
        }
        requireCompleted(original);
        requireWithinWindow(original);
        if (reversalRequestRepository.findByTransactionId(transactionId).isPresent()) {
            throw new ReversalNotAllowedException("A reversal was already requested for this transaction");
        }

        reversalRequestRepository.save(ReversalRequest.builder()
                .transactionId(transactionId)
                .requestedBy(SecurityUtil.getCurrentUserId())
                .status(ReversalRequest.Status.PENDING)
                .build());
        auditService.logAction("REVERSAL_REQUESTED", "Transaction", transactionId,
                null, ReversalRequest.Status.PENDING.name(), "Reversal requested by the sender");
        notificationService.notify(original.getDestinationWallet(), Notification.Type.REVERSAL_REQUESTED,
                original.getAmount(), source);

        return convertToResponse(original, ReversalRequest.Status.PENDING.name());
    }

    /** The recipient (or an admin) accepts the request: the money goes back. */
    @Transactional
    public TransactionResponse approveReversal(String transactionId, HttpServletRequest httpRequest) {
        Transaction original = lockTransaction(transactionId);
        Map<String, Wallet> locked = lockWalletsOf(original);
        Wallet destination = destinationOf(original, locked);

        ReversalRequest request = pendingRequestFor(transactionId, destination);
        // A blocked recipient must not move money, not even to give it back.
        if (!SecurityUtil.isAdmin()) {
            requireActive(destination, "Wallet is not active");
        }

        TransactionResponse response = applyReversal(original, locked, httpRequest);
        resolve(request, ReversalRequest.Status.APPROVED);
        notificationService.notify(sourceOf(original, locked), Notification.Type.REVERSAL_APPROVED,
                original.getAmount(), destination);
        afterCommit(() -> metrics.transactionCompleted("REVERSAL"));
        return response;
    }

    /** The recipient (or an admin) refuses the request. Final: it cannot be asked again. */
    @Transactional
    public TransactionResponse rejectReversal(String transactionId) {
        Transaction original = lockTransaction(transactionId);
        ReversalRequest request = pendingRequestFor(transactionId, original.getDestinationWallet());

        resolve(request, ReversalRequest.Status.REJECTED);
        auditService.logAction("REVERSAL_REJECTED", "Transaction", transactionId,
                ReversalRequest.Status.PENDING.name(), ReversalRequest.Status.REJECTED.name(),
                "Reversal request refused");
        notificationService.notify(original.getSourceWallet(), Notification.Type.REVERSAL_REJECTED,
                original.getAmount(), original.getDestinationWallet());

        return convertToResponse(original, ReversalRequest.Status.REJECTED.name());
    }

    private ReversalRequest pendingRequestFor(String transactionId, Wallet destination) {
        // Ownership first, so a stranger cannot learn whether a request exists.
        if (!SecurityUtil.isOwnerOrAdmin(destination != null ? ownerId(destination) : null)) {
            throw new AccessDeniedException("Only the recipient can answer this reversal request");
        }
        return reversalRequestRepository.findByTransactionId(transactionId)
                .filter(r -> r.getStatus() == ReversalRequest.Status.PENDING)
                .orElseThrow(() -> new ReversalNotAllowedException("There is no pending reversal request"));
    }

    private void resolve(ReversalRequest request, ReversalRequest.Status status) {
        request.setStatus(status);
        request.setResolvedBy(SecurityUtil.getCurrentUserId());
        request.setResolvedAt(Instant.now(clock));
        reversalRequestRepository.save(request);
    }

    private Transaction lockTransaction(String transactionId) {
        return transactionRepository.findByIdWithLock(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException("Transaction not found: " + transactionId));
    }

    private Map<String, Wallet> lockWalletsOf(Transaction original) {
        // getId() on a lazy proxy does not load the wallet, so wallet state is only ever read
        // AFTER the row lock has been taken.
        return lockWallets(Stream.of(original.getSourceWallet(), original.getDestinationWallet())
                .filter(Objects::nonNull)
                .map(Wallet::getId)
                .toList());
    }

    private static Wallet sourceOf(Transaction original, Map<String, Wallet> locked) {
        return original.getSourceWallet() != null ? locked.get(original.getSourceWallet().getId()) : null;
    }

    private static Wallet destinationOf(Transaction original, Map<String, Wallet> locked) {
        return original.getDestinationWallet() != null
                ? locked.get(original.getDestinationWallet().getId()) : null;
    }

    private static void requireCompleted(Transaction original) {
        if (original.getStatus() == TransactionStatus.REVERSED) {
            throw new ReversalNotAllowedException("Transaction already reversed");
        }
        if (original.getStatus() != TransactionStatus.COMPLETED) {
            throw new ReversalNotAllowedException("Only completed transactions can be reversed");
        }
    }

    private void requireWithinWindow(Transaction original) {
        if (!isWithinReversalWindow(original.getCreatedAt(), Instant.now(clock), reversalUserWindowMinutes)) {
            throw new ReversalNotAllowedException(String.format(
                    "The %d-minute window to reverse this transaction has expired. Please contact an administrator.",
                    reversalUserWindowMinutes));
        }
    }

    /** Moves the money back. Callers have already locked the rows and checked who is asking. */
    private TransactionResponse applyReversal(Transaction original, Map<String, Wallet> locked,
                                              HttpServletRequest httpRequest) {
        Wallet source = sourceOf(original, locked);
        Wallet destination = destinationOf(original, locked);

        if (original.getType() == TransactionType.REVERSAL) {
            throw new ReversalNotAllowedException("A reversal transaction cannot itself be reversed");
        }
        requireCompleted(original);

        Transaction reversal = switch (original.getType()) {
            case DEPOSIT -> reverseDeposit(original, destination, httpRequest);
            case TRANSFER -> reverseTransfer(original, source, destination, httpRequest);
            case WITHDRAWAL -> reverseWithdrawal(original, source, httpRequest);
            default -> throw new ReversalNotAllowedException(
                    "Transactions of type " + original.getType() + " cannot be reversed");
        };

        // Capture the status BEFORE changing it: the audit entry used to record the new status
        // as the "old" value.
        TransactionStatus previousStatus = original.getStatus();
        original.setStatus(TransactionStatus.REVERSED);
        transactionRepository.save(original);

        auditService.logAction("REVERSE_TRANSACTION", "Transaction", original.getId(),
                previousStatus.name(), TransactionStatus.REVERSED.name(),
                "Reversed by " + reversal.getTransactionId());

        return convertToResponse(reversal);
    }

    private void authorizeReversal(Transaction original, Wallet source) {
        if (SecurityUtil.isAdmin()) {
            return;
        }

        boolean isOwnWithdrawal = original.getType() == TransactionType.WITHDRAWAL
                && source != null
                && Objects.equals(ownerId(source), SecurityUtil.getCurrentUserId());

        if (!isOwnWithdrawal) {
            throw new AccessDeniedException("You don't have permission to reverse this transaction");
        }
        requireWithinWindow(original);
    }

    /** The deadline itself is still inside the window; one instant later is not. */
    static boolean isWithinReversalWindow(Instant createdAt, Instant now, long windowMinutes) {
        return !now.isAfter(createdAt.plus(Duration.ofMinutes(windowMinutes)));
    }

    private Transaction reverseDeposit(Transaction original, Wallet wallet, HttpServletRequest httpRequest) {
        requireNotClosed(wallet);
        requireFundsForReversal(wallet, original.getAmount(),
                "The wallet no longer holds enough balance to reverse this deposit");

        BigDecimal balanceBefore = wallet.getBalance();
        wallet.debit(original.getAmount());
        walletRepository.save(wallet);

        return saveReversal(original, wallet, null, balanceBefore, wallet.getBalance(), httpRequest);
    }

    private Transaction reverseTransfer(Transaction original, Wallet source, Wallet destination,
                                        HttpServletRequest httpRequest) {
        requireNotClosed(source);
        requireNotClosed(destination);
        // Business rule: if the recipient already spent the money the transfer cannot be undone.
        requireFundsForReversal(destination, original.getAmount(),
                "The recipient no longer has enough balance to reverse this transfer");

        BigDecimal debitedBalanceBefore = destination.getBalance();
        destination.debit(original.getAmount());
        source.credit(original.getAmount());
        walletRepository.save(destination);
        walletRepository.save(source);

        // Money flows destination -> source, so the reversal's source is the original recipient.
        return saveReversal(original, destination, source,
                debitedBalanceBefore, destination.getBalance(), httpRequest);
    }

    private Transaction reverseWithdrawal(Transaction original, Wallet wallet, HttpServletRequest httpRequest) {
        requireNotClosed(wallet);

        BigDecimal balanceBefore = wallet.getBalance();
        wallet.credit(original.getAmount());
        walletRepository.save(wallet);

        return saveReversal(original, null, wallet, balanceBefore, wallet.getBalance(), httpRequest);
    }

    /**
     * Writes the REVERSAL ledger entry. Same convention as transfers: source = wallet that was
     * debited, destination = wallet that was credited, and balanceBefore/After describe the
     * DEBITED wallet (or the credited one when nothing was debited, i.e. a withdrawal reversal).
     */
    private Transaction saveReversal(Transaction original, Wallet debited, Wallet credited,
                                     BigDecimal balanceBefore, BigDecimal balanceAfter,
                                     HttpServletRequest httpRequest) {
        return transactionRepository.save(Transaction.builder()
                .transactionId(generateTransactionId())
                .amount(original.getAmount())
                .type(TransactionType.REVERSAL)
                .status(TransactionStatus.COMPLETED)
                .description("Reversal of transaction: " + original.getTransactionId())
                .currency(original.getCurrency())
                .sourceWallet(debited)
                .destinationWallet(credited)
                .balanceBefore(balanceBefore)
                .balanceAfter(balanceAfter)
                .ipAddress(RequestUtil.getClientIp(httpRequest))
                .userAgent(RequestUtil.getUserAgent(httpRequest))
                .build());
    }

    // ------------------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------------------

    /**
     * Locks the given wallets (SELECT ... FOR UPDATE) in ascending ID order. Every code path that
     * locks more than one wallet must go through here: a single global lock order is what rules
     * out deadlocks between concurrent A->B / B->A operations.
     */
    private Map<String, Wallet> lockWallets(List<String> walletIds) {
        Map<String, Wallet> locked = new LinkedHashMap<>();
        for (String id : new TreeSet<>(walletIds)) {
            locked.put(id, walletRepository.findByIdWithLock(id)
                    .orElseThrow(() -> new WalletNotFoundException("Wallet not found: " + id)));
        }
        return locked;
    }

    private static String ownerId(Wallet wallet) {
        return wallet.getUser() != null ? wallet.getUser().getId() : null;
    }

    private static void requireActive(Wallet wallet, String message) {
        if (wallet.getStatus() != Wallet.WalletStatus.ACTIVE) {
            throw new IllegalStateException(message);
        }
    }

    private static void requireNotClosed(Wallet wallet) {
        if (wallet.getStatus() == Wallet.WalletStatus.CLOSED) {
            throw new ReversalNotAllowedException("Wallet " + wallet.getWalletNumber() + " is closed");
        }
    }

    private static void requireFundsForReversal(Wallet wallet, BigDecimal amount, String message) {
        if (wallet.getBalance().compareTo(amount) < 0) {
            throw new ReversalNotAllowedException(message);
        }
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private String generateTransactionId() {
        // 16 hex chars (64 bits) after the timestamp: a same-millisecond collision is negligible,
        // and the column is VARCHAR(50) (3 + 13 + 16 = 32 chars).
        return "TXN" + System.currentTimeMillis()
                + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
    }

    private TransactionResponse convertToResponse(Transaction transaction) {
        return convertToResponse(transaction, null);
    }

    private TransactionResponse convertToResponse(Transaction transaction, String reversalRequestStatus) {
        // balanceBefore/After describe ONE wallet (the debited one; the credited one when nothing
        // was debited). Only its owner or an admin may see them: the other party must not learn it.
        Wallet balanceWallet = transaction.getSourceWallet() != null
                ? transaction.getSourceWallet() : transaction.getDestinationWallet();
        boolean showBalances = balanceWallet != null && SecurityUtil.isOwnerOrAdmin(ownerId(balanceWallet));
        return TransactionResponse.builder()
                .id(transaction.getId())
                .transactionId(transaction.getTransactionId())
                .amount(transaction.getAmount())
                .type(transaction.getType().name())
                .status(transaction.getStatus().name())
                .description(transaction.getDescription())
                .currency(transaction.getCurrency().name())
                .sourceWalletId(transaction.getSourceWallet() != null ?
                        transaction.getSourceWallet().getId() : null)
                .destinationWalletId(transaction.getDestinationWallet() != null ?
                        transaction.getDestinationWallet().getId() : null)
                .balanceBefore(showBalances ? transaction.getBalanceBefore() : null)
                .balanceAfter(showBalances ? transaction.getBalanceAfter() : null)
                .reversalRequestStatus(reversalRequestStatus)
                .createdAt(transaction.getCreatedAt())
                .build();
    }

    /**
     * Internal signal: a deposit/withdrawal/transfer was rejected by a business rule AFTER ownership was
     * verified. It rolls back the money-movement transaction and carries what is needed to
     * write the audit entry; the public methods unwrap it and rethrow the original
     * exception, so it never reaches the exception handler.
     */
    private static final class RejectedOperationException extends RuntimeException {
        private final transient RuntimeException reason;
        private final TransactionType type;
        private final BigDecimal amount;
        private final String description;
        private final String sourceWalletId;
        private final String destinationWalletId;

        RejectedOperationException(RuntimeException reason, TransactionType type, BigDecimal amount,
                                   String description, String sourceWalletId, String destinationWalletId) {
            super(reason.getMessage(), reason, false, false);
            this.reason = reason;
            this.type = type;
            this.amount = amount;
            this.description = description;
            this.sourceWalletId = sourceWalletId;
            this.destinationWalletId = destinationWalletId;
        }

        RuntimeException getReason() {
            return reason;
        }
    }
}
