package com.pulsepay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pulsepay.entity.IdempotencyKey;
import com.pulsepay.exception.IdempotencyConflictException;
import com.pulsepay.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Provides at-most-once execution for mutating operations keyed by a client-supplied
 * {@code Idempotency-Key}.
 *
 * <p>Behaviour:
 * <ul>
 *   <li>No key supplied → the action runs normally (no idempotency guarantee).</li>
 *   <li>Key seen before with the same request body → the stored response is replayed
 *       without re-running the action.</li>
 *   <li>Key seen before with a <em>different</em> body → {@link IdempotencyConflictException}.</li>
 * </ul>
 *
 * <p>The unique constraint on {@code (user_id, idempotency_key)} is the ultimate guard:
 * combined with the pessimistic account lock taken by the caller, a true concurrent
 * duplicate causes the losing transaction to roll back rather than double-apply.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class IdempotencyService {

    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;

    public <T> T execute(UUID userId, String idempotencyKey, Object request,
                         Class<T> responseType, Supplier<T> action) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return action.get();
        }

        String requestHash = hash(request);
        Optional<IdempotencyKey> existing =
                repository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);

        if (existing.isPresent()) {
            IdempotencyKey record = existing.get();
            if (!record.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "Idempotency-Key already used with a different request payload");
            }
            return deserialize(record.getResponseBody(), responseType);
        }

        T result = action.get();

        IdempotencyKey record = IdempotencyKey.builder()
                .idempotencyKey(idempotencyKey)
                .userId(userId)
                .requestHash(requestHash)
                .responseStatus(200)
                .responseBody(serialize(result))
                .build();
        repository.save(record);

        return result;
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialise idempotent response", e);
        }
    }

    private <T> T deserialize(String body, Class<T> type) {
        try {
            return objectMapper.readValue(body, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to deserialise stored idempotent response", e);
        }
    }

    private String hash(Object request) {
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(request);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            // Fall back to a stable-but-weak hash rather than failing the request.
            return HexFormat.of().formatHex(
                    String.valueOf(request).getBytes(StandardCharsets.UTF_8));
        }
    }
}
