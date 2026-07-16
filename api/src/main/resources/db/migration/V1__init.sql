-- PulsePay initial schema
-- Money is stored as NUMERIC(19,4) to avoid floating point rounding errors.

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name     VARCHAR(255) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE accounts (
    id             UUID PRIMARY KEY,
    user_id        UUID NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    account_number VARCHAR(20)   NOT NULL UNIQUE,
    balance        NUMERIC(19, 4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    currency       VARCHAR(3)    NOT NULL DEFAULT 'USD',
    version        BIGINT        NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_accounts_account_number ON accounts (account_number);

-- Transaction types: DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT
-- Status: PENDING, COMPLETED, FAILED
CREATE TABLE transactions (
    id                       UUID PRIMARY KEY,
    account_id               UUID NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    counterparty_account_id  UUID REFERENCES accounts (id) ON DELETE SET NULL,
    type                     VARCHAR(20)   NOT NULL,
    amount                   NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    status                   VARCHAR(20)   NOT NULL,
    description              VARCHAR(255),
    created_at               TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_transactions_account_created ON transactions (account_id, created_at DESC);

-- Idempotency: a client-supplied key uniquely identifies a mutating request.
-- We store the outcome so a retry returns the original response instead of
-- executing the operation twice.
CREATE TABLE idempotency_keys (
    id               UUID PRIMARY KEY,
    idempotency_key  VARCHAR(255) NOT NULL,
    user_id          UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    request_hash     VARCHAR(64)  NOT NULL,
    response_status  INT          NOT NULL,
    response_body    TEXT         NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_idempotency_user_key UNIQUE (user_id, idempotency_key)
);
