package com.payledger.service;

import com.payledger.dto.request.TransferRequest;
import com.payledger.dto.response.TransactionResponse;
import com.payledger.entity.LedgerEntry;
import com.payledger.entity.Transaction;
import com.payledger.entity.User;
import com.payledger.entity.Wallet;
import com.payledger.enums.Role;
import com.payledger.enums.TransactionStatus;
import com.payledger.enums.WalletStatus;
import com.payledger.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
public class TransactionConcurrencyTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private IdempotencyKeyRepository idempotencyKeyRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    private User sender;
    private User receiver;
    private Wallet senderWallet;
    private Wallet receiverWallet;

    private final BigDecimal initialBalance = new BigDecimal("200.00");
    private final BigDecimal transferAmount = new BigDecimal("10.00");

    @BeforeEach
    void setUp() {
        // Purge tables to ensure a clean test execution environment
        idempotencyKeyRepository.deleteAll();
        ledgerEntryRepository.deleteAll();
        transactionRepository.deleteAll();
        walletRepository.deleteAll();
        auditLogRepository.deleteAll();
        userRepository.deleteAll();

        // Seed users
        sender = User.builder()
                .email("sender_concurrent@test.com")
                .passwordHash("hashed")
                .role(Role.USER)
                .build();
        sender = userRepository.save(sender);

        receiver = User.builder()
                .email("receiver_concurrent@test.com")
                .passwordHash("hashed")
                .role(Role.USER)
                .build();
        receiver = userRepository.save(receiver);

        // Seed wallets
        senderWallet = Wallet.builder()
                .user(sender)
                .balance(initialBalance)
                .status(WalletStatus.ACTIVE)
                .build();
        senderWallet = walletRepository.save(senderWallet);

        receiverWallet = Wallet.builder()
                .user(receiver)
                .balance(new BigDecimal("0.00"))
                .status(WalletStatus.ACTIVE)
                .build();
        receiverWallet = walletRepository.save(receiverWallet);
    }

    @Test
    void testConcurrentTransfers() throws InterruptedException, ExecutionException {
        int threadsCount = 20;
        ExecutorService executorService = Executors.newFixedThreadPool(threadsCount);
        List<Callable<Boolean>> tasks = new ArrayList<>();

        for (int i = 0; i < threadsCount; i++) {
            final String key = "idempotency-key-concurrent-" + i;
            tasks.add(() -> {
                try {
                    TransferRequest request = new TransferRequest(receiverWallet.getId(), null, transferAmount);
                    transactionService.transfer(sender.getId(), key, request);
                    return true;
                } catch (ObjectOptimisticLockingFailureException e) {
                    // Expect ObjectOptimisticLockingFailureException specifically
                    return false;
                }
            });
        }

        // Run all tasks concurrently
        List<Future<Boolean>> futures = executorService.invokeAll(tasks);
        executorService.shutdown();
        executorService.awaitTermination(10, TimeUnit.SECONDS);

        int codeSuccessCount = 0;
        for (Future<Boolean> future : futures) {
            if (future.get()) {
                codeSuccessCount++;
            }
        }

        // Fetch current records from DB
        List<Transaction> dbTransactions = transactionRepository.findAll();
        long dbSuccessCount = dbTransactions.stream()
                .filter(t -> t.getStatus() == TransactionStatus.SUCCESS)
                .count();

        // Total successful transaction count should match successful balance updates
        assertEquals(dbSuccessCount, codeSuccessCount, "Code success count should match database SUCCESS count");

        Wallet updatedSenderWallet = walletRepository.findById(senderWallet.getId()).orElseThrow();
        Wallet updatedReceiverWallet = walletRepository.findById(receiverWallet.getId()).orElseThrow();

        // Calculate expected balances
        BigDecimal totalSubtracted = transferAmount.multiply(new BigDecimal(dbSuccessCount));
        BigDecimal expectedSenderBalance = initialBalance.subtract(totalSubtracted);
        BigDecimal expectedReceiverBalance = new BigDecimal("0.00").add(totalSubtracted);

        // Assert 1: Final wallet balances match expectations
        assertEquals(expectedSenderBalance, updatedSenderWallet.getBalance(), "Sender balance is incorrect");
        assertEquals(expectedReceiverBalance, updatedReceiverWallet.getBalance(), "Receiver balance is incorrect");

        // Assert 2: Number of LedgerEntry rows equals 2 * successful transactions
        List<LedgerEntry> ledgerEntries = ledgerEntryRepository.findAll();
        assertEquals(2 * dbSuccessCount, ledgerEntries.size(), "Ledger entry count should be 2 times successful transactions count");

        // Assert 3: No two transactions share the same idempotency key
        long distinctKeysCount = idempotencyKeyRepository.count();
        assertEquals(dbSuccessCount, distinctKeysCount, "Number of distinct idempotency key records should match successful transactions");

        // Assert 4: Confirm every thread created a persistent transaction record (SUCCESS or FAILED)
        assertEquals(20, dbTransactions.size(), "Total transactions in the database should be exactly 20");
        long dbFailedCount = dbTransactions.stream()
                .filter(t -> t.getStatus() == TransactionStatus.FAILED)
                .count();
        assertEquals(20 - dbSuccessCount, dbFailedCount, "Number of failed transactions should match remainder of threads");
    }
}
