CREATE TABLE telegram_links (
    subject text PRIMARY KEY,
    customer_id bigint NOT NULL UNIQUE CHECK (customer_id > 0),
    code_hash bytea UNIQUE,
    expires_at timestamptz,
    telegram_id bigint UNIQUE CHECK (telegram_id > 0),
    last_message bigint NOT NULL DEFAULT 0,
    stage text CHECK (stage IN ('AMOUNT','MONTHS','CONFIRM')),
    amount numeric CHECK (amount > 0),
    months integer CHECK (months > 0),
    confirmation_hash bytea,
    CHECK ((telegram_id IS NULL AND code_hash IS NOT NULL AND expires_at IS NOT NULL)
        OR (telegram_id IS NOT NULL AND code_hash IS NULL)),
    CHECK (stage IS NULL OR (telegram_id IS NOT NULL AND expires_at IS NOT NULL))
);
