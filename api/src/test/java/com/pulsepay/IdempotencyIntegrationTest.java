package com.pulsepay;

import com.pulsepay.dto.AmountRequest;
import com.pulsepay.dto.AuthResponse;
import com.pulsepay.dto.RegisterRequest;
import com.pulsepay.dto.TransactionResponse;
import com.pulsepay.entity.Account;
import com.pulsepay.repository.AccountRepository;
import com.pulsepay.service.AuthService;
import com.pulsepay.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    AuthService authService;
    @Autowired
    TransactionService transactionService;
    @Autowired
    AccountRepository accountRepository;

    @Test
    void repeatedDepositWithSameKeyIsAppliedOnce() {
        AuthResponse res = authService.register(
                new RegisterRequest("idem-" + UUID.randomUUID() + "@example.com", "password123", "Idem User"));
        UUID userId = res.user().id();
        String key = UUID.randomUUID().toString();
        AmountRequest request = new AmountRequest(new BigDecimal("40.00"), "salary");

        TransactionResponse first = transactionService.deposit(userId, request, key);
        TransactionResponse second = transactionService.deposit(userId, request, key);

        // Same logical result replayed, balance moved only once.
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(balanceOf(userId)).isEqualByComparingTo("40.00");
    }

    @Test
    void differentKeysProduceDistinctDeposits() {
        AuthResponse res = authService.register(
                new RegisterRequest("idem-" + UUID.randomUUID() + "@example.com", "password123", "Idem User"));
        UUID userId = res.user().id();
        AmountRequest request = new AmountRequest(new BigDecimal("40.00"), "salary");

        transactionService.deposit(userId, request, UUID.randomUUID().toString());
        transactionService.deposit(userId, request, UUID.randomUUID().toString());

        assertThat(balanceOf(userId)).isEqualByComparingTo("80.00");
    }

    private BigDecimal balanceOf(UUID userId) {
        return accountRepository.findByUserId(userId).map(Account::getBalance).orElseThrow();
    }
}
