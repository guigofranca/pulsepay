package com.pulsepay;

import com.pulsepay.dto.AccountResponse;
import com.pulsepay.dto.AmountRequest;
import com.pulsepay.dto.AuthResponse;
import com.pulsepay.dto.LoginRequest;
import com.pulsepay.dto.RegisterRequest;
import com.pulsepay.dto.TransactionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuthFlowIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Test
    void fullHappyPathThroughTheRestApi() {
        String email = "flow-" + UUID.randomUUID() + "@example.com";

        // Register -> 201 with token
        ResponseEntity<AuthResponse> register = rest.postForEntity(
                "/auth/register",
                new RegisterRequest(email, "password123", "Flow User"),
                AuthResponse.class);
        assertThat(register.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(register.getBody()).isNotNull();
        assertThat(register.getBody().token()).isNotBlank();

        // Login -> 200 with token
        ResponseEntity<AuthResponse> login = rest.postForEntity(
                "/auth/login", new LoginRequest(email, "password123"), AuthResponse.class);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        String token = login.getBody().token();

        // /accounts/me starts at zero
        ResponseEntity<AccountResponse> me = rest.exchange(
                "/accounts/me", HttpMethod.GET, new HttpEntity<>(bearer(token)), AccountResponse.class);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody().balance()).isEqualByComparingTo("0.00");

        // Deposit -> 201, balance updated
        ResponseEntity<TransactionResponse> deposit = rest.exchange(
                "/transactions/deposit", HttpMethod.POST,
                new HttpEntity<>(new AmountRequest(new BigDecimal("150.00"), "payday"), bearer(token)),
                TransactionResponse.class);
        assertThat(deposit.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<AccountResponse> after = rest.exchange(
                "/accounts/me", HttpMethod.GET, new HttpEntity<>(bearer(token)), AccountResponse.class);
        assertThat(after.getBody().balance()).isEqualByComparingTo("150.00");
    }

    @Test
    void protectedEndpointWithoutTokenReturns401() {
        ResponseEntity<String> res = rest.getForEntity("/accounts/me", String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void withdrawingMoreThanBalanceReturns422() {
        String email = "flow-" + UUID.randomUUID() + "@example.com";
        AuthResponse auth = rest.postForEntity("/auth/register",
                new RegisterRequest(email, "password123", "Flow User"), AuthResponse.class).getBody();

        ResponseEntity<String> res = rest.exchange(
                "/transactions/withdraw", HttpMethod.POST,
                new HttpEntity<>(new AmountRequest(new BigDecimal("10.00"), "nope"), bearer(auth.token())),
                String.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    private HttpHeaders bearer(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }
}
