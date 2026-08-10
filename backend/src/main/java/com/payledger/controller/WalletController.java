package com.payledger.controller;

import com.payledger.dto.response.WalletResponse;
import com.payledger.entity.Wallet;
import com.payledger.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

@RestController
@RequestMapping("/api/wallet")
@RequiredArgsConstructor
@Tag(name = "Wallet", description = "Endpoints for user wallet lookups.")
public class WalletController {

    private final WalletService walletService;

    @GetMapping("/me")
    @Operation(summary = "Get user's wallet details", description = "Fetches the wallet balance, status, and creation metadata for the logged-in user.")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved wallet details.")
    @ApiResponse(responseCode = "401", description = "Unauthorized access.")
    @ApiResponse(responseCode = "404", description = "Wallet not found.")
    public ResponseEntity<WalletResponse> getMyWallet() {
        String principal = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID userId = UUID.fromString(principal);
        Wallet wallet = walletService.getWalletByUserId(userId);
        return ResponseEntity.ok(mapToResponse(wallet));
    }

    private WalletResponse mapToResponse(Wallet wallet) {
        return WalletResponse.builder()
                .id(wallet.getId())
                .userId(wallet.getUser().getId())
                .email(wallet.getUser().getEmail())
                .balance(wallet.getBalance())
                .status(wallet.getStatus())
                .createdAt(wallet.getCreatedAt())
                .build();
    }
}
