--liquibase formatted sql
--changeset ibrahim:007
CREATE TABLE borrow_outbox (
    id UUID PRIMARY KEY,
    borrow_id BIGINT NOT NULL REFERENCES borrows(id),
    event_type VARCHAR(16) NOT NULL CHECK (event_type IN ('BORROWED', 'RETURNED')),
    payload JSONB NOT NULL,
    correlation_id VARCHAR(64) NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PUBLISHED','FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(120),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    UNIQUE (borrow_id, event_type)
);
CREATE INDEX idx_outbox_pending ON borrow_outbox(next_attempt_at, created_at) WHERE status = 'PENDING';
CREATE INDEX idx_outbox_published ON borrow_outbox(published_at) WHERE status = 'PUBLISHED';
--rollback DROP TABLE borrow_outbox;
