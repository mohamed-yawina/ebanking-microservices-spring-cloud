CREATE TABLE credit_requests (
    id UUID PRIMARY KEY,
    reference VARCHAR(128) NOT NULL UNIQUE,
    customer_id BIGINT NOT NULL,
    amount NUMERIC NOT NULL,
    duration_months INTEGER NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    channel VARCHAR(16) NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    advisor_subject VARCHAR(255),
    decision_reason TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT credit_reference_not_blank CHECK (reference ~ '[^[:space:]]'),
    CONSTRAINT credit_customer_positive CHECK (customer_id > 0),
    CONSTRAINT credit_amount_positive_finite CHECK (amount > 0 AND amount < 'Infinity'::numeric),
    CONSTRAINT credit_duration_positive CHECK (duration_months > 0),
    CONSTRAINT credit_status_valid CHECK (status IN ('PENDING', 'ACCEPTED', 'REFUSED')),
    CONSTRAINT credit_channel_valid CHECK (channel IN ('ANGULAR', 'TELEGRAM')),
    CONSTRAINT credit_version_nonnegative CHECK (version >= 0),
    CONSTRAINT credit_decision_consistent CHECK (
        (status = 'PENDING' AND decided_at IS NULL AND advisor_subject IS NULL AND decision_reason IS NULL)
        OR
        (status IN ('ACCEPTED', 'REFUSED') AND decided_at IS NOT NULL AND decided_at >= submitted_at
            AND advisor_subject IS NOT NULL AND advisor_subject ~ '[^[:space:]]'
            AND (decision_reason IS NULL OR decision_reason ~ '[^[:space:]]')
            AND (status <> 'REFUSED' OR decision_reason IS NOT NULL))
    )
);

CREATE INDEX credit_requests_customer_submitted_idx ON credit_requests (customer_id, submitted_at);
CREATE INDEX credit_requests_status_submitted_idx ON credit_requests (status, submitted_at);
CREATE INDEX credit_requests_submitted_idx ON credit_requests (submitted_at);
