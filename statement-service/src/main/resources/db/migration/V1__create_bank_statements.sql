CREATE TABLE bank_statements (
    id UUID PRIMARY KEY,
    account_id VARCHAR(255) NOT NULL,
    customer_id BIGINT NOT NULL,
    statement_month DATE NOT NULL,
    opening_balance NUMERIC(60,30) NOT NULL,
    closing_balance NUMERIC(60,30) NOT NULL,
    total_debit NUMERIC(60,30) NOT NULL,
    total_credit NUMERIC(60,30) NOT NULL,
    operation_count BIGINT NOT NULL,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_statement_account_month
        UNIQUE (account_id, statement_month),

    CONSTRAINT ck_statement_month
        CHECK (EXTRACT(DAY FROM statement_month) = 1),

    CONSTRAINT ck_statement_amounts
        CHECK (
            opening_balance >= 0
            AND closing_balance >= 0
            AND total_debit >= 0
            AND total_credit >= 0
            AND operation_count > 0
        ),

    CONSTRAINT ck_statement_balance
        CHECK (
            closing_balance =
            opening_balance + total_credit - total_debit
        )
);

CREATE TABLE statement_operations (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    statement_id UUID NOT NULL,
    operation_id UUID NOT NULL,
    ledger_sequence BIGINT NOT NULL,
    direction VARCHAR(10) NOT NULL,
    amount NUMERIC(60,30) NOT NULL,
    booked_at TIMESTAMPTZ NOT NULL,
    previous_balance NUMERIC(60,30) NOT NULL,
    resulting_balance NUMERIC(60,30) NOT NULL,

    CONSTRAINT fk_operation_statement
        FOREIGN KEY (statement_id)
        REFERENCES bank_statements(id)
        ON DELETE CASCADE,

    CONSTRAINT uk_statement_operation
        UNIQUE (statement_id, operation_id),

    CONSTRAINT uk_statement_sequence
        UNIQUE (statement_id, ledger_sequence),

    CONSTRAINT ck_operation_direction
        CHECK (direction IN ('DEBIT', 'CREDIT')),

    CONSTRAINT ck_operation_amount
        CHECK (
            amount > 0
            AND previous_balance >= 0
            AND resulting_balance >= 0
            AND ledger_sequence > 0
        ),

    CONSTRAINT ck_operation_balance
        CHECK (
            resulting_balance = previous_balance +
            CASE WHEN direction = 'CREDIT'
                THEN amount ELSE -amount END
        )
);

CREATE INDEX idx_statement_customer_month
    ON bank_statements(customer_id, statement_month DESC);

CREATE INDEX idx_statement_operation_date
    ON statement_operations(statement_id, booked_at);
