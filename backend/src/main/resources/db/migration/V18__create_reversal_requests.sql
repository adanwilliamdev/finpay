-- A sender can no longer pull a transfer back alone: they ask, and the recipient (or an admin)
-- decides. One request per transaction, so a rejected sender cannot keep insisting.
CREATE TABLE reversal_requests (
    id             VARCHAR(36) PRIMARY KEY,
    transaction_id VARCHAR(36) NOT NULL UNIQUE REFERENCES transactions (id) ON DELETE CASCADE,
    requested_by   VARCHAR(36) NOT NULL,
    status         VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    resolved_by    VARCHAR(36),
    resolved_at    TIMESTAMP WITH TIME ZONE
);
