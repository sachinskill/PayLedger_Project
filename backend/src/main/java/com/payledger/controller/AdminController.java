package com.payledger.controller;

import com.payledger.dto.request.WalletStatusRequest;
import com.payledger.dto.response.*;
import com.payledger.entity.AuditLog;
import com.payledger.entity.User;
import com.payledger.entity.Wallet;
import com.payledger.enums.TransactionStatus;
import com.payledger.repository.UserRepository;
import com.payledger.repository.WalletRepository;
import com.payledger.service.AuditService;
import com.payledger.service.TransactionService;
import com.payledger.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Tag(name = "Admin Operations", description = "Endpoints restricted to administrative users (ROLE_ADMIN) for monitoring and control.")
public class AdminController {

    private final UserRepository userRepository;
    private final TransactionService transactionService;
    private final AuditService auditService;
    private final WalletService walletService;
    private final WalletRepository walletRepository;

    @GetMapping("/users")
    @Operation(summary = "List all users", description = "Retrieves a paginated list of all users registered on the platform.")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved user list.")
    public ResponseEntity<PagedResponse<UserResponse>> getUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<User> usersPage = userRepository.findAll(pageable);
        Page<UserResponse> responsePage = usersPage.map(u -> {
            Wallet wallet = walletRepository.findByUserId(u.getId()).orElse(null);
            return UserResponse.builder()
                    .id(u.getId())
                    .email(u.getEmail())
                    .role(u.getRole())
                    .createdAt(u.getCreatedAt())
                    .walletId(wallet != null ? wallet.getId() : null)
                    .walletBalance(wallet != null ? wallet.getBalance() : null)
                    .walletStatus(wallet != null ? wallet.getStatus() : null)
                    .build();
        });
        return ResponseEntity.ok(PagedResponse.fromPage(responsePage));
    }

    @GetMapping("/transactions")
    @Operation(summary = "List all transactions", description = "Retrieves a paginated and filterable list of all transactions across all user wallets.")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved transaction list.")
    public ResponseEntity<PagedResponse<TransactionResponse>> getAllTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<TransactionResponse> result = transactionService.getAllTransactions(status, from, to, search, pageable);
        return ResponseEntity.ok(PagedResponse.fromPage(result));
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "View audit logs", description = "Retrieves system audit logs. Filterable by user ID and search keyword matching actions or details.")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved audit logs.")
    public ResponseEntity<PagedResponse<AuditLogResponse>> getAuditLogs(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<AuditLog> logPage = auditService.getAuditLogs(userId, search, pageable);
        Page<AuditLogResponse> responsePage = logPage.map(l -> AuditLogResponse.builder()
                .id(l.getId())
                .userId(l.getUser() != null ? l.getUser().getId() : null)
                .userEmail(l.getUser() != null ? l.getUser().getEmail() : null)
                .action(l.getAction())
                .details(l.getDetails())
                .createdAt(l.getCreatedAt())
                .build());
        return ResponseEntity.ok(PagedResponse.fromPage(responsePage));
    }

    @PatchMapping("/wallets/{walletId}/status")
    @Operation(summary = "Update wallet status", description = "Allows admins to update a wallet's status (e.g., set to FROZEN to halt transfers, or ACTIVE to resume them).")
    @ApiResponse(responseCode = "200", description = "Wallet status updated successfully.")
    @ApiResponse(responseCode = "404", description = "Wallet not found.")
    public ResponseEntity<WalletResponse> updateWalletStatus(
            @PathVariable UUID walletId,
            @Valid @RequestBody WalletStatusRequest request) {
        Wallet wallet = walletService.updateWalletStatus(walletId, request.getStatus());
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
