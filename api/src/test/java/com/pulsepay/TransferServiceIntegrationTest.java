package com.pulsepay;

import com.pulsepay.dto.AmountRequest;
import com.pulsepay.dto.AuthResponse;
import com.pulsepay.dto.RegisterRequest;
import com.pulsepay.dto.TransferRequest;
import com.pulsepay.entity.Account;
import com.pulsepay.exception.BadRequestException;
import com.pulsepay.exception.InsufficientFundsException;
import com.pulsepay.repository.AccountRepository;
import com.pulsepay.repository.TransactionRepository;
import com.pulsepay.service.AuthService;
import com.pulsepay.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    AuthService authService;
    @Autowired
    TransactionService transactionService;
    @Autowired
    AccountRepository accountRepository;
    @Autowired
    TransactionRepository transactionRepository;

    private record Party(UUID userId, String accountNumber) {
    }

    private Party register(String email) {
        AuthResponse res = authService.register(
                new RegisterRequest(email, "password123", "Test User"));
        return new Party(res.user().id(), res.user().accountNumber());
    }

    private BigDecimal balanceOf(UUID userId) {
        return accountRepository.findByUserId(userId).map(Account::getBalance).orElseThrow();
    }

    @Test
    void transferMovesMoneyBetweenAccounts() {
        Party alice = register(uniqueEmail());
        Party bob = register(uniqueEmail());
        transactionService.deposit(alice.userId(), new AmountRequest(new BigDecimal("100.00"), "seed"), null);

        transactionService.transfer(alice.userId(),
                new TransferRequest(bob.accountNumber(), new BigDecimal("30.00"), "lunch"), null);

        assertThat(balanceOf(alice.userId())).isEqualByComparingTo("70.00");
        assertThat(balanceOf(bob.userId())).isEqualByComparingTo("30.00");
    }

    @Test
    void transferWithInsufficientFundsIsRejectedAndLeavesBalancesUnchanged() {
        Party alice = register(uniqueEmail());
        Party bob = register(uniqueEmail());
        transactionService.deposit(alice.userId(), new AmountRequest(new BigDecimal("20.00"), "seed"), null);

        assertThatThrownBy(() -> transactionService.transfer(alice.userId(),
                new TransferRequest(bob.accountNumber(), new BigDecimal("50.00"), "too much"), null))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(balanceOf(alice.userId())).isEqualByComparingTo("20.00");
        assertThat(balanceOf(bob.userId())).isEqualByComparingTo("0.00");
    }

    @Test
    void transferToOwnAccountIsRejected() {
        Party alice = register(uniqueEmail());
        transactionService.deposit(alice.userId(), new AmountRequest(new BigDecimal("10.00"), "seed"), null);

        assertThatThrownBy(() -> transactionService.transfer(alice.userId(),
                new TransferRequest(alice.accountNumber(), new BigDecimal("5.00"), "self"), null))
                .isInstanceOf(BadRequestException.class);
    }

    /**
     * Fires many concurrent transfers that together demand more than the available
     * balance. Locking must ensure exactly {@code balance / amount} succeed, the account
     * is never overdrawn, and money is conserved.
     */
    @Test
    void concurrentTransfersNeverOverdrawTheAccount() throws Exception {
        Party alice = register(uniqueEmail());
        Party bob = register(uniqueEmail());
        transactionService.deposit(alice.userId(), new AmountRequest(new BigDecimal("100.00"), "seed"), null);

        int threads = 20;                       // 20 attempts of 10.00 each = 200.00 demanded
        BigDecimal amount = new BigDecimal("10.00");
        int expectedSuccesses = 10;             // only 100.00 is available

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                startGate.await();
                try {
                    transactionService.transfer(alice.userId(),
                            new TransferRequest(bob.accountNumber(), amount, "concurrent"), null);
                    successes.incrementAndGet();
                } catch (InsufficientFundsException expected) {
                    insufficient.incrementAndGet();
                }
                return null;
            });
        }

        List<Future<Void>> futures = new ArrayList<>();
        for (Callable<Void> task : tasks) {
            futures.add(pool.submit(task));
        }
        startGate.countDown();
        for (Future<Void> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertThat(successes.get()).isEqualTo(expectedSuccesses);
        assertThat(insufficient.get()).isEqualTo(threads - expectedSuccesses);
        assertThat(balanceOf(alice.userId())).isEqualByComparingTo("0.00");
        assertThat(balanceOf(bob.userId())).isEqualByComparingTo("100.00");
    }

    private String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}
