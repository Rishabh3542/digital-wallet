CREATE TABLE IF NOT EXISTS wallets (
    handle VARCHAR(24) PRIMARY KEY CHECK (handle ~ '^[a-z][a-z0-9_]{2,23}$'),
    password_hash VARCHAR(100) NOT NULL,
    balance_paise BIGINT NOT NULL DEFAULT 100000 CHECK (balance_paise >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS transfers (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sender VARCHAR(24) NOT NULL REFERENCES wallets(handle),
    recipient VARCHAR(24) NOT NULL REFERENCES wallets(handle),
    amount_paise BIGINT NOT NULL CHECK (amount_paise BETWEEN 1 AND 100000000),
    request_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CHECK (sender <> recipient),
    UNIQUE (sender, request_id)
);

CREATE INDEX IF NOT EXISTS sent_history ON transfers (sender, id DESC);
CREATE INDEX IF NOT EXISTS received_history ON transfers (recipient, id DESC);
