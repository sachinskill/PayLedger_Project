package com.payledger.service;

import com.payledger.entity.Wallet;
import com.payledger.enums.WalletStatus;
import com.payledger.exception.WalletNotFoundException;
import com.payledger.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Wallet getWalletByUserId(UUID userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found for user ID: " + userId));
    }

    @Transactional
    public Wallet updateWalletStatus(UUID walletId, WalletStatus status) {
        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found with ID: " + walletId));

        wallet.setStatus(status);
        wallet = walletRepository.save(wallet);

        auditService.logAction(
                wallet.getUser(),
                "WALLET_STATUS_CHANGE",
                "Wallet status updated to: " + status
        );

        return wallet;
    }
}
