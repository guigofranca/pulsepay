package com.pulsepay.repository;

import com.pulsepay.entity.Account;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    Optional<Account> findByUserId(UUID userId);

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);

    /**
     * Id-only projections used before taking a pessimistic lock. Fetching a scalar
     * (rather than a managed entity) keeps the account out of the persistence context,
     * so the subsequent {@code SELECT ... FOR UPDATE} loads fresh state — including the
     * current {@code @Version} — instead of returning a stale cached instance.
     */
    @Query("select a.id from Account a where a.userId = :userId")
    Optional<UUID> findIdByUserId(@Param("userId") UUID userId);

    @Query("select a.id from Account a where a.accountNumber = :accountNumber")
    Optional<UUID> findIdByAccountNumber(@Param("accountNumber") String accountNumber);

    /**
     * Loads an account with a pessimistic write lock ({@code SELECT ... FOR UPDATE}),
     * serialising concurrent balance mutations on the same account.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.userId = :userId")
    Optional<Account> findByUserIdForUpdate(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.accountNumber = :accountNumber")
    Optional<Account> findByAccountNumberForUpdate(@Param("accountNumber") String accountNumber);
}
