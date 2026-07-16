package com.pulsepay.service;

import com.pulsepay.dto.AmountRequest;
import com.pulsepay.dto.TransactionResponse;
import com.pulsepay.dto.TransferRequest;
import com.pulsepay.entity.Account;
import com.pulsepay.entity.Transaction;
import com.pulsepay.entity.TransactionStatus;
import com.pulsepay.entity.TransactionType;
import com.pulsepay.exception.BadRequestException;
import com.pulsepay.exception.InsufficientFundsException;
import com.pulsepay.exception.ResourceNotFoundException;
import com.pulsepay.mapper.DtoMapper;
import com.pulsepay.repository.AccountRepository;
import com.pulsepay.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final IdempotencyService idempotencyService;
    private final DtoMapper mapper;

    @Transactional
    public TransactionResponse deposit(UUID userId, AmountRequest request, String idempotencyKey) {
        return idempotencyService.execute(userId, idempotencyKey, request, TransactionResponse.class,
                () -> doDeposit(userId, request));
    }

    @Transactional
    public TransactionResponse withdraw(UUID userId, AmountRequest request, String idempotencyKey) {
        return idempotencyService.execute(userId, idempotencyKey, request, TransactionResponse.class,
                () -> doWithdraw(userId, request));
    }

    @Transactional
    public TransactionResponse transfer(UUID userId, TransferRequest request, String idempotencyKey) {
        return idempotencyService.execute(userId, idempotencyKey, request, TransactionResponse.class,
                () -> doTransfer(userId, request));
    }

    private TransactionResponse doDeposit(UUID userId, AmountRequest request) {
        BigDecimal amount = request.amount();
        Account account = lockOwnAccount(userId);

        account.setBalance(account.getBalance().add(amount));
        accountRepository.save(account);

        Transaction tx = record(account.getId(), null, TransactionType.DEPOSIT, amount,
                TransactionStatus.COMPLETED, request.description());
        return mapper.toTransactionResponse(tx, null);
    }

    private TransactionResponse doWithdraw(UUID userId, AmountRequest request) {
        BigDecimal amount = request.amount();
        Account account = lockOwnAccount(userId);

        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds for this withdrawal");
        }

        account.setBalance(account.getBalance().subtract(amount));
        accountRepository.save(account);

        Transaction tx = record(account.getId(), null, TransactionType.WITHDRAWAL, amount,
                TransactionStatus.COMPLETED, request.description());
        return mapper.toTransactionResponse(tx, null);
    }

    private TransactionResponse doTransfer(UUID userId, TransferRequest request) {
        BigDecimal amount = request.amount();

        // Resolve ids only (no managed entities yet) so the locked reads below load
        // fresh rows — see AccountRepository#findIdByUserId.
        UUID senderId = accountRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for current user"));
        UUID recipientId = accountRepository
                .findIdByAccountNumber(request.recipientAccountNumber().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Recipient account not found"));

        if (senderId.equals(recipientId)) {
            throw new BadRequestException("Cannot transfer to your own account");
        }

        // Lock both rows in a deterministic order (by id) to avoid deadlocks when two
        // transfers touch the same pair of accounts in opposite directions.
        Account first;
        Account second;
        if (senderId.compareTo(recipientId) < 0) {
            first = lockById(senderId);
            second = lockById(recipientId);
        } else {
            first = lockById(recipientId);
            second = lockById(senderId);
        }
        Account sender = first.getId().equals(senderId) ? first : second;
        Account recipient = sender == first ? second : first;

        if (sender.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds for this transfer");
        }

        sender.setBalance(sender.getBalance().subtract(amount));
        recipient.setBalance(recipient.getBalance().add(amount));
        accountRepository.save(sender);
        accountRepository.save(recipient);

        record(recipient.getId(), sender.getId(), TransactionType.TRANSFER_IN, amount,
                TransactionStatus.COMPLETED, request.description());
        Transaction outgoing = record(sender.getId(), recipient.getId(), TransactionType.TRANSFER_OUT,
                amount, TransactionStatus.COMPLETED, request.description());

        return mapper.toTransactionResponse(outgoing, recipient.getAccountNumber());
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> history(UUID userId, Pageable pageable) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for current user"));

        Page<Transaction> page = transactionRepository.findByAccountId(account.getId(), pageable);

        Map<UUID, String> accountNumbers = resolveCounterpartyNumbers(page);
        return page.map(tx -> mapper.toTransactionResponse(tx,
                tx.getCounterpartyAccountId() == null ? null
                        : accountNumbers.get(tx.getCounterpartyAccountId())));
    }

    private Map<UUID, String> resolveCounterpartyNumbers(Page<Transaction> page) {
        Set<UUID> ids = page.getContent().stream()
                .map(Transaction::getCounterpartyAccountId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> result = new HashMap<>();
        accountRepository.findAllById(ids)
                .forEach(a -> result.put(a.getId(), a.getAccountNumber()));
        return result;
    }

    private Account lockOwnAccount(UUID userId) {
        return accountRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for current user"));
    }

    private Account lockById(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

    private Transaction record(UUID accountId, UUID counterpartyId, TransactionType type,
                               BigDecimal amount, TransactionStatus status, String description) {
        Transaction tx = Transaction.builder()
                .accountId(accountId)
                .counterpartyAccountId(counterpartyId)
                .type(type)
                .amount(amount)
                .status(status)
                .description(description)
                .build();
        return transactionRepository.save(tx);
    }
}
