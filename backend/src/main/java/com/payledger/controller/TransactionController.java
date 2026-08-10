package com.payledger.controller;

import com.payledger.dto.request.TransferRequest;
import com.payledger.dto.response.PagedResponse;
import com.payledger.dto.response.TransactionResponse;
import com.payledger.enums.TransactionStatus;
import com.payledger.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Endpoints for funds transfer and user transaction history.")
public class TransactionController {

    private final TransactionService transactionService;

    @PostMapping("/transfer")
    @Operation(summary = "Transfer money", description = "Executes an atomic transfer from the authenticated user's wallet to another user's wallet (by ID or Email). Enforces idempotency via the required Idempotency-Key header.")
    @ApiResponse(responseCode = "200", description = "Transfer successful / idempotency key result returned.")
    @ApiResponse(responseCode = "400", description = "Validation or payload error.")
    @ApiResponse(responseCode = "401", description = "Unauthorized.")
    @ApiResponse(responseCode = "403", description = "Source or destination wallet is frozen.")
    @ApiResponse(responseCode = "404", description = "Wallet not found.")
    @ApiResponse(responseCode = "409", description = "Insufficient balance or concurrent modification.")
    public ResponseEntity<TransactionResponse> transfer(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {

        String principal = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID fromUserId = UUID.fromString(principal);

        TransactionResponse response = transactionService.transfer(fromUserId, idempotencyKey, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "Get transaction history", description = "Retrieves a paginated list of transactions involving the authenticated user (either as sender or receiver). Filterable by status, date ranges, and search terms.")
    @ApiResponse(responseCode = "200", description = "Successfully retrieved transaction history.")
    public ResponseEntity<PagedResponse<TransactionResponse>> getMyTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        String principal = (String) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID userId = UUID.fromString(principal);

        Pageable pageable = PageRequest.of(page, size);
        Page<TransactionResponse> result = transactionService.getUserTransactions(userId, status, from, to, search, pageable);

        return ResponseEntity.ok(PagedResponse.fromPage(result));
    }
}
