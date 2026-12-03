-- Banking User Service initial schema.
-- Tables use lower-case snake_case; `users` avoids the reserved word `user`.

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(500) NOT NULL,
    date_of_birth DATE         NOT NULL,
    password_hash VARCHAR(500) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_name_not_blank CHECK (btrim(name) <> '')
);

CREATE INDEX idx_users_date_of_birth ON users (date_of_birth);
CREATE INDEX idx_users_name_prefix ON users (name text_pattern_ops);

CREATE TABLE accounts (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT        NOT NULL,
    balance         NUMERIC(19, 2) NOT NULL,
    initial_deposit NUMERIC(19, 2) NOT NULL,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ux_accounts_user_id UNIQUE (user_id),
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_accounts_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT ck_accounts_initial_deposit_non_negative CHECK (initial_deposit >= 0)
);

CREATE TABLE email_data (
    id      BIGSERIAL PRIMARY KEY,
    user_id BIGINT       NOT NULL,
    email   VARCHAR(200) NOT NULL,
    CONSTRAINT ux_email_data_email UNIQUE (email),
    CONSTRAINT fk_email_data_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_email_data_email_lowercase CHECK (email = lower(email))
);

CREATE INDEX idx_email_data_user_id ON email_data (user_id);

CREATE TABLE phone_data (
    id      BIGSERIAL PRIMARY KEY,
    user_id BIGINT      NOT NULL,
    phone   VARCHAR(13) NOT NULL,
    CONSTRAINT ux_phone_data_phone UNIQUE (phone),
    CONSTRAINT fk_phone_data_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_phone_data_phone_format CHECK (phone ~ '^7[0-9]{10}$')
);

CREATE INDEX idx_phone_data_user_id ON phone_data (user_id);

CREATE TABLE transfers (
    id              BIGSERIAL PRIMARY KEY,
    from_user_id    BIGINT         NOT NULL,
    to_user_id      BIGINT         NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL,
    idempotency_key VARCHAR(64),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_transfers_from_user FOREIGN KEY (from_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transfers_to_user FOREIGN KEY (to_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_transfers_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_transfers_distinct_users CHECK (from_user_id <> to_user_id)
);

CREATE UNIQUE INDEX ux_transfers_idempotency_key
    ON transfers (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_transfers_from_user_created ON transfers (from_user_id, created_at DESC);
CREATE INDEX idx_transfers_to_user_created ON transfers (to_user_id, created_at DESC);
