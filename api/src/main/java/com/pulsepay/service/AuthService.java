package com.pulsepay.service;

import com.pulsepay.dto.AuthResponse;
import com.pulsepay.dto.LoginRequest;
import com.pulsepay.dto.RegisterRequest;
import com.pulsepay.dto.UserResponse;
import com.pulsepay.entity.Account;
import com.pulsepay.entity.User;
import com.pulsepay.exception.ConflictException;
import com.pulsepay.mapper.DtoMapper;
import com.pulsepay.repository.AccountRepository;
import com.pulsepay.repository.UserRepository;
import com.pulsepay.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DtoMapper mapper;

    private final SecureRandom random = new SecureRandom();

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .build();
        user = userRepository.save(user);

        Account account = Account.builder()
                .userId(user.getId())
                .accountNumber(generateUniqueAccountNumber())
                .balance(BigDecimal.ZERO)
                .currency("USD")
                .build();
        account = accountRepository.save(account);

        return buildAuthResponse(user, account.getAccountNumber());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        String accountNumber = accountRepository.findByUserId(user.getId())
                .map(Account::getAccountNumber)
                .orElse(null);

        return buildAuthResponse(user, accountNumber);
    }

    private AuthResponse buildAuthResponse(User user, String accountNumber) {
        String token = jwtService.generateToken(user.getId(), user.getEmail());
        UserResponse userResponse = mapper.toUserResponse(user, accountNumber);
        return AuthResponse.of(token, jwtService.getExpirationMs(), userResponse);
    }

    private String generateUniqueAccountNumber() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = "PP" + String.format("%010d", (long) (random.nextDouble() * 1_000_000_0000L));
            if (!accountRepository.existsByAccountNumber(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique account number");
    }
}
