package com.pulsepay.controller;

import com.pulsepay.dto.AccountResponse;
import com.pulsepay.security.SecurityUtils;
import com.pulsepay.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/accounts")
@RequiredArgsConstructor
@Tag(name = "Accounts", description = "Wallet account information")
public class AccountController {

    private final AccountService accountService;

    @Operation(summary = "Get the current user's account and balance")
    @GetMapping("/me")
    public ResponseEntity<AccountResponse> me() {
        return ResponseEntity.ok(accountService.getForUser(SecurityUtils.currentUserId()));
    }
}
