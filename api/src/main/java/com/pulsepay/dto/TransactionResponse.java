package com.pulsepay.dto;

import com.pulsepay.entity.TransactionStatus;
import com.pulsepay.entity.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        TransactionType type,
        BigDecimal amount,
        TransactionStatus status,
        String description,
        String counterpartyAccountNumber,
        Instant createdAt
) {
}
