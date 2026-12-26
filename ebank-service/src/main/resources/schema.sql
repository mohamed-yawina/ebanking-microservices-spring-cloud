CREATE TABLE IF NOT EXISTS ledger (
    seq BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account VARCHAR(255) NOT NULL,
    operation_id UUID NOT NULL,
    direction VARCHAR(6) NOT NULL CHECK (direction IN ('DEBIT','CREDIT')),
    amount NUMERIC(60,30) NOT NULL CHECK (amount > 0),
    booked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    previous_balance NUMERIC(60,30) NOT NULL,
    resulting_balance NUMERIC(60,30) NOT NULL CHECK (resulting_balance >= 0),
    published_at TIMESTAMP WITH TIME ZONE,
    UNIQUE(account, operation_id),
    CHECK (resulting_balance = previous_balance + CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END)
);
CREATE INDEX IF NOT EXISTS statement_idx ON ledger(account, booked_at, seq);
CREATE INDEX IF NOT EXISTS relay_idx ON ledger(published_at, seq);

-- Persistent account ownership for monthly bank statements.
CREATE TABLE IF NOT EXISTS account_ownership (
    account_id VARCHAR(255) PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    registered_at TIMESTAMP WITH TIME ZONE
        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (customer_id > 0)
);

CREATE INDEX IF NOT EXISTS account_ownership_customer_idx
    ON account_ownership(customer_id);
