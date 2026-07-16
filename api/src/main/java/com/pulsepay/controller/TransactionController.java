package com.pulsepay.controller;

import com.pulsepay.dto.AmountRequest;
import com.pulsepay.dto.PageResponse;
import com.pulsepay.dto.TransactionResponse;
import com.pulsepay.dto.TransferRequest;
import com.pulsepay.security.SecurityUtils;
import com.pulsepay.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Deposits, withdrawals, transfers and history")
public class TransactionController {

    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final int MAX_PAGE_SIZE = 100;

    private final TransactionService transactionService;

    @Operation(summary = "Deposit money into your own account")
    @PostMapping("/deposit")
    public ResponseEntity<TransactionResponse> deposit(
            @Parameter(in = ParameterIn.HEADER, description = "Optional key for safe retries")
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody AmountRequest request) {
        UUID userId = SecurityUtils.currentUserId();
        TransactionResponse response = transactionService.deposit(userId, request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Withdraw money from your own account")
    @PostMapping("/withdraw")
    public ResponseEntity<TransactionResponse> withdraw(
            @Parameter(in = ParameterIn.HEADER, description = "Optional key for safe retries")
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody AmountRequest request) {
        UUID userId = SecurityUtils.currentUserId();
        TransactionResponse response = transactionService.withdraw(userId, request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Transfer money to another user's account")
    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @Parameter(in = ParameterIn.HEADER, description = "Optional key for safe retries")
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        UUID userId = SecurityUtils.currentUserId();
        TransactionResponse response = transactionService.transfer(userId, request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "List your transaction history, newest first (paginated)")
    @GetMapping
    public ResponseEntity<PageResponse<TransactionResponse>> history(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int safePage = Math.max(page, 0);
        PageRequest pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<TransactionResponse> result =
                transactionService.history(SecurityUtils.currentUserId(), pageable);
        return ResponseEntity.ok(PageResponse.from(result, tx -> tx));
    }
}
