package com.pulsepay.service;

import com.pulsepay.dto.AccountResponse;
import com.pulsepay.entity.Account;
import com.pulsepay.exception.ResourceNotFoundException;
import com.pulsepay.mapper.DtoMapper;
import com.pulsepay.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final DtoMapper mapper;

    @Transactional(readOnly = true)
    public AccountResponse getForUser(UUID userId) {
        Account account = accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for current user"));
        return mapper.toAccountResponse(account);
    }
}
