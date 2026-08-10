package com.payledger.service;

import com.payledger.dto.request.TransferRequest;
import com.payledger.dto.response.TransactionResponse;
import com.payledger.entity.IdempotencyKey;
import com.payledger.entity.Transaction;
import com.payledger.entity.User;
import com.payledger.entity.Wallet;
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
import com.payledger.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private IdempotencyKeyRepository idempotencyKeyRepository;

    @Mock
    private TransactionLifecycleService transactionLifecycleService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private TransactionService transactionService;

    private UUID fromUserId;
    private UUID toWalletId;
    private Wallet fromWallet;
    private Wallet toWallet;
    private User fromUser;
    private User toUser;

    @BeforeEach
    void setUp() {
        fromUserId = UUID.randomUUID();
        toWalletId = UUID.randomUUID();

        fromUser = User.builder().id(fromUserId).email("sender@test.com").build();
        toUser = User.builder().id(UUID.randomUUID()).email("receiver@test.com").build();

        fromWallet = Wallet.builder()
                .id(UUID.randomUUID())
                .user(fromUser)
                .balance(new BigDecimal("100.00"))
                .status(WalletStatus.ACTIVE)
                .version(0)
                .build();

        toWallet = Wallet.builder()
                .id(toWalletId)
                .user(toUser)
                .balance(new BigDecimal("50.00"))
                .status(WalletStatus.ACTIVE)
                .version(0)
                .build();
    }

    @Test
    void transfer_happyPath_shouldSucceed() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("40.00"));

        Transaction pendingTx = Transaction.builder()
                .id(UUID.randomUUID())
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(new BigDecimal("40.00"))
                .status(TransactionStatus.PENDING)
                .build();

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.empty());
        when(walletRepository.findByUserId(fromUserId)).thenReturn(Optional.of(fromWallet));
        when(walletRepository.findById(toWalletId)).thenReturn(Optional.of(toWallet));
        when(transactionLifecycleService.createPendingTransaction(any(), any(), any())).thenReturn(pendingTx);
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        TransactionResponse response = transactionService.transfer(fromUserId, idempotencyKeyVal, request);

        // Assert
        assertNotNull(response);
        assertEquals(TransactionStatus.SUCCESS, response.getStatus());
        assertEquals(new BigDecimal("40.00"), response.getAmount());
        assertEquals(fromWallet.getId(), response.getFromWalletId());
        assertEquals(toWallet.getId(), response.getToWalletId());
        assertEquals(new BigDecimal("60.00"), fromWallet.getBalance());
        assertEquals(new BigDecimal("90.00"), toWallet.getBalance());

        verify(walletRepository, times(1)).save(fromWallet);
        verify(walletRepository, times(1)).save(toWallet);
        verify(ledgerEntryRepository, times(2)).save(any());
        verify(idempotencyKeyRepository, times(1)).save(any());
        verify(transactionLifecycleService, never()).markTransactionFailed(any(), any());
    }

    @Test
    void transfer_insufficientBalance_shouldThrowExceptionAndMarkFailed() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("150.00"));

        Transaction pendingTx = Transaction.builder()
                .id(UUID.randomUUID())
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(new BigDecimal("150.00"))
                .status(TransactionStatus.PENDING)
                .build();

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.empty());
        when(walletRepository.findByUserId(fromUserId)).thenReturn(Optional.of(fromWallet));
        when(walletRepository.findById(toWalletId)).thenReturn(Optional.of(toWallet));
        when(transactionLifecycleService.createPendingTransaction(any(), any(), any())).thenReturn(pendingTx);

        // Act & Assert
        assertThrows(InsufficientBalanceException.class, () ->
                transactionService.transfer(fromUserId, idempotencyKeyVal, request)
        );

        verify(walletRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
        verify(transactionLifecycleService, times(1)).markTransactionFailed(eq(pendingTx.getId()), any());
    }

    @Test
    void transfer_walletNotFound_shouldThrowExceptionAndNotCreatePending() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("40.00"));

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.empty());
        when(walletRepository.findByUserId(fromUserId)).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(WalletNotFoundException.class, () ->
                transactionService.transfer(fromUserId, idempotencyKeyVal, request)
        );

        verify(transactionLifecycleService, never()).createPendingTransaction(any(), any(), any());
        verify(walletRepository, never()).save(any());
    }

    @Test
    void transfer_frozenWallet_shouldThrowExceptionAndMarkFailed() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("40.00"));
        fromWallet.setStatus(WalletStatus.FROZEN);

        Transaction pendingTx = Transaction.builder()
                .id(UUID.randomUUID())
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(new BigDecimal("40.00"))
                .status(TransactionStatus.PENDING)
                .build();

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.empty());
        when(walletRepository.findByUserId(fromUserId)).thenReturn(Optional.of(fromWallet));
        when(walletRepository.findById(toWalletId)).thenReturn(Optional.of(toWallet));
        when(transactionLifecycleService.createPendingTransaction(any(), any(), any())).thenReturn(pendingTx);

        // Act & Assert
        assertThrows(WalletFrozenException.class, () ->
                transactionService.transfer(fromUserId, idempotencyKeyVal, request)
        );

        verify(walletRepository, never()).save(any());
        verify(transactionLifecycleService, times(1)).markTransactionFailed(eq(pendingTx.getId()), any());
    }

    @Test
    void transfer_selfTransfer_shouldThrowSelfTransferException() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(fromWallet.getId(), null, new BigDecimal("40.00"));

        // Setup wallet findByUserId to return fromWallet, and findById of fromWallet.getId() to also return fromWallet
        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.empty());
        when(walletRepository.findByUserId(fromUserId)).thenReturn(Optional.of(fromWallet));
        when(walletRepository.findById(fromWallet.getId())).thenReturn(Optional.of(fromWallet));

        // Act & Assert
        assertThrows(SelfTransferException.class, () ->
                transactionService.transfer(fromUserId, idempotencyKeyVal, request)
        );

        verify(transactionLifecycleService, never()).createPendingTransaction(any(), any(), any());
    }

    @Test
    void transfer_duplicateIdempotencyKey_withMatchingHash_shouldReturnOriginalResult() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("40.00"));

        Transaction originalTx = Transaction.builder()
                .id(UUID.randomUUID())
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(new BigDecimal("40.00"))
                .status(TransactionStatus.SUCCESS)
                .createdAt(LocalDateTime.now())
                .build();

        IdempotencyKey key = IdempotencyKey.builder()
                .keyValue(idempotencyKeyVal)
                .transaction(originalTx)
                .requestHash(computeRequestHash(request))
                .expiresAt(LocalDateTime.now().plusHours(1))
                .build();

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.of(key));

        // Act
        TransactionResponse response = transactionService.transfer(fromUserId, idempotencyKeyVal, request);

        // Assert
        assertNotNull(response);
        assertEquals(originalTx.getId(), response.getId());
        assertEquals(TransactionStatus.SUCCESS, response.getStatus());

        // Verify no lifecycle creation ran
        verify(transactionLifecycleService, never()).createPendingTransaction(any(), any(), any());
        verify(walletRepository, never()).findByUserId(any());
        verify(walletRepository, never()).save(any());
    }

    @Test
    void transfer_duplicateIdempotencyKey_withMismatchingHash_shouldThrowIdempotencyKeyConflictException() {
        // Arrange
        String idempotencyKeyVal = "key-123";
        TransferRequest request = new TransferRequest(toWalletId, null, new BigDecimal("40.00"));

        Transaction originalTx = Transaction.builder()
                .id(UUID.randomUUID())
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(new BigDecimal("10.00")) // Mismatching amount
                .status(TransactionStatus.SUCCESS)
                .createdAt(LocalDateTime.now())
                .build();

        IdempotencyKey key = IdempotencyKey.builder()
                .keyValue(idempotencyKeyVal)
                .transaction(originalTx)
                .requestHash("mismatching-hash-value")
                .expiresAt(LocalDateTime.now().plusHours(1))
                .build();

        when(idempotencyKeyRepository.findById(idempotencyKeyVal)).thenReturn(Optional.of(key));

        // Act & Assert
        assertThrows(IdempotencyKeyConflictException.class, () ->
                transactionService.transfer(fromUserId, idempotencyKeyVal, request)
        );

        // Verify no lifecycle creation ran
        verify(transactionLifecycleService, never()).createPendingTransaction(any(), any(), any());
        verify(walletRepository, never()).findByUserId(any());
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
            throw new RuntimeException(ex);
        }
    }
}
