package com.payledger.service;

import com.payledger.dto.request.TransferRequest;
import com.payledger.dto.response.TransactionResponse;
import com.payledger.entity.IdempotencyKey;
import com.payledger.entity.LedgerEntry;
import com.payledger.entity.Transaction;
import com.payledger.entity.Wallet;
import com.payledger.enums.EntryType;
import com.payledger.enums.TransactionStatus;
import com.payledger.enums.WalletStatus;
import com.payledger.exception.IdempotencyKeyConflictException;
import com.payledger.exception.InsufficientBalanceException;
import com.payledger.exception.SelfTransferException;
import com.payledger.exception.WalletFrozenException;
import com.payledger.exception.WalletNotFoundException;
import com.payledger.repository.IdempotencyKeyRepository;
import com.payledger.repository.LedgerEntryRepository;
import com.payledger.repository.TransactionRepository;
import com.payledger.repository.TransactionSpecifications;
import com.payledger.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final TransactionLifecycleService transactionLifecycleService;
    private final AuditService auditService;

    @Transactional
    public TransactionResponse transfer(UUID fromUserId, String idempotencyKeyVal, TransferRequest request) {
        String incomingHash = computeRequestHash(request);

        // 1. Check idempotency keys for the given key and validate consistency hash
        if (idempotencyKeyVal != null) {
            Optional<IdempotencyKey> existingKey = idempotencyKeyRepository.findById(idempotencyKeyVal);
            if (existingKey.isPresent()) {
                IdempotencyKey key = existingKey.get();
                if (key.getExpiresAt().isAfter(LocalDateTime.now())) {
                    if (incomingHash.equals(key.getRequestHash())) {
                        return mapToResponse(key.getTransaction());
                    } else {
                        throw new IdempotencyKeyConflictException("Idempotency key conflict: key already exists for a different transaction request");
                    }
                } else {
                    idempotencyKeyRepository.delete(key);
                }
            }
        }

        // 2. Load source wallet and destination wallet
        Wallet sourceWallet = walletRepository.findByUserId(fromUserId)
                .orElseThrow(() -> new WalletNotFoundException("Source wallet not found for user: " + fromUserId));

        Wallet destWallet;
        if (request.getToWalletId() != null) {
            destWallet = walletRepository.findById(request.getToWalletId())
                    .orElseThrow(() -> new WalletNotFoundException("Destination wallet not found with ID: " + request.getToWalletId()));
        } else if (request.getToEmail() != null && !request.getToEmail().isBlank()) {
            destWallet = walletRepository.findByUserEmail(request.getToEmail())
                    .orElseThrow(() -> new WalletNotFoundException("Destination wallet not found with email: " + request.getToEmail()));
        } else {
            throw new WalletNotFoundException("Destination wallet ID or email must be specified");
        }

        // Fix 2: Throw SelfTransferException instead of IllegalArgumentException
        if (sourceWallet.getId().equals(destWallet.getId())) {
            throw new SelfTransferException("Cannot transfer funds to the same wallet");
        }

        // Fix 1: Create a Transaction row with status PENDING in a SEPARATE transaction (Propagation.REQUIRES_NEW)
        BigDecimal amount = request.getAmount();
        Transaction transaction = transactionLifecycleService.createPendingTransaction(sourceWallet, destWallet, amount);

        try {
            // 3. Throw WalletFrozenException if either wallet has status FROZEN
            if (sourceWallet.getStatus() == WalletStatus.FROZEN) {
                throw new WalletFrozenException("Source wallet is frozen");
            }
            if (destWallet.getStatus() == WalletStatus.FROZEN) {
                throw new WalletFrozenException("Destination wallet is frozen");
            }

            // 4. Throw InsufficientBalanceException if source balance < amount
            if (sourceWallet.getBalance().compareTo(amount) < 0) {
                throw new InsufficientBalanceException("Insufficient funds in source wallet");
            }

            // 6. Debit source wallet, credit destination wallet (let OptimisticLockException propagate)
            sourceWallet.setBalance(sourceWallet.getBalance().subtract(amount));
            destWallet.setBalance(destWallet.getBalance().add(amount));

            walletRepository.save(sourceWallet);
            walletRepository.save(destWallet);

            // 7. Create exactly two LedgerEntry rows: one DEBIT, one CREDIT
            LedgerEntry debitEntry = LedgerEntry.builder()
                    .wallet(sourceWallet)
                    .transaction(transaction)
                    .entryType(EntryType.DEBIT)
                    .amount(amount)
                    .build();
            ledgerEntryRepository.save(debitEntry);

            LedgerEntry creditEntry = LedgerEntry.builder()
                    .wallet(destWallet)
                    .transaction(transaction)
                    .entryType(EntryType.CREDIT)
                    .amount(amount)
                    .build();
            ledgerEntryRepository.save(creditEntry);

            // 8. Update Transaction status to SUCCESS (commits with the outer transaction)
            transaction.setStatus(TransactionStatus.SUCCESS);
            transaction = transactionRepository.save(transaction);

            // 9. Write an AuditLog entry
            auditService.logAction(
                    sourceWallet.getUser(),
                    "WALLET_TRANSFER",
                    String.format("Transferred %s to wallet %s (Transaction ID: %s)", amount, destWallet.getId(), transaction.getId())
            );

            // 10. Store the idempotency key with transaction ID, expiry, and request hash
            if (idempotencyKeyVal != null) {
                IdempotencyKey newKey = IdempotencyKey.builder()
                        .keyValue(idempotencyKeyVal)
                        .transaction(transaction)
                        .requestHash(incomingHash)
                        .expiresAt(LocalDateTime.now().plusHours(24))
                        .build();
                idempotencyKeyRepository.save(newKey);
            }

            // Force flush so that version conflicts/database updates are executed and caught inside the try block
            walletRepository.flush();

            return mapToResponse(transaction);

        } catch (Exception ex) {
            // Fix 1: Mark transaction status as FAILED in a SEPARATE transaction
            transactionLifecycleService.markTransactionFailed(transaction.getId(), ex.getMessage());
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getUserTransactions(
            UUID userId,
            TransactionStatus status,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search,
            Pageable pageable) {
        Page<Transaction> page = transactionRepository.findAll(
                TransactionSpecifications.forUser(userId, status, fromDate, toDate, search), pageable);
        return page.map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getAllTransactions(
            TransactionStatus status,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search,
            Pageable pageable) {
        Page<Transaction> page = transactionRepository.findAll(
                TransactionSpecifications.forAdmin(status, fromDate, toDate, search), pageable);
        return page.map(this::mapToResponse);
    }

    private String computeRequestHash(TransferRequest request) {
        try {
            String toWalletStr = request.getToWalletId() != null ? request.getToWalletId().toString() : "";
            String toEmailStr = request.getToEmail() != null ? request.getToEmail().trim().toLowerCase() : "";
            String amountStr = request.getAmount() != null
                    ? request.getAmount().setScale(2, RoundingMode.HALF_UP).toPlainString()
                    : "0.00";

            String rawString = toWalletStr + "|" + toEmailStr + "|" + amountStr;

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawString.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception ex) {
            throw new RuntimeException("Error computing request hash", ex);
        }
    }

    private TransactionResponse mapToResponse(Transaction t) {
        return TransactionResponse.builder()
                .id(t.getId())
                .fromWalletId(t.getFromWallet().getId())
                .fromUserEmail(t.getFromWallet().getUser().getEmail())
                .toWalletId(t.getToWallet().getId())
                .toUserEmail(t.getToWallet().getUser().getEmail())
                .amount(t.getAmount())
                .status(t.getStatus())
                .failureReason(t.getFailureReason())
                .createdAt(t.getCreatedAt())
                .build();
    }
}
