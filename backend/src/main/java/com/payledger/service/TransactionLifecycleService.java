package com.payledger.service;

import com.payledger.entity.Transaction;
import com.payledger.entity.Wallet;
import com.payledger.enums.TransactionStatus;
import com.payledger.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionLifecycleService {

    private final TransactionRepository transactionRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Transaction createPendingTransaction(Wallet fromWallet, Wallet toWallet, BigDecimal amount) {
        Transaction transaction = Transaction.builder()
                .fromWallet(fromWallet)
                .toWallet(toWallet)
                .amount(amount)
                .status(TransactionStatus.PENDING)
                .build();
        return transactionRepository.save(transaction);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markTransactionFailed(UUID transactionId, String reason) {
        transactionRepository.findById(transactionId).ifPresent(tx -> {
            tx.setStatus(TransactionStatus.FAILED);
            tx.setFailureReason(reason != null && reason.length() > 255 ? reason.substring(0, 255) : reason);
            transactionRepository.save(tx);
        });
    }
}
