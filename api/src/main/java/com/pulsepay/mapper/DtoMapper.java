package com.pulsepay.mapper;

import com.pulsepay.dto.AccountResponse;
import com.pulsepay.dto.TransactionResponse;
import com.pulsepay.dto.UserResponse;
import com.pulsepay.entity.Account;
import com.pulsepay.entity.Transaction;
import com.pulsepay.entity.User;
import org.springframework.stereotype.Component;

@Component
public class DtoMapper {

    public UserResponse toUserResponse(User user, String accountNumber) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), accountNumber);
    }

    public AccountResponse toAccountResponse(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getAccountNumber(),
                account.getBalance(),
                account.getCurrency());
    }

    public TransactionResponse toTransactionResponse(Transaction tx, String counterpartyAccountNumber) {
        return new TransactionResponse(
                tx.getId(),
                tx.getType(),
                tx.getAmount(),
                tx.getStatus(),
                tx.getDescription(),
                counterpartyAccountNumber,
                tx.getCreatedAt());
    }
}
