--liquibase formatted sql
--changeset ibrahim:007
CREATE TABLE refresh_tokens
(
    id          UUID PRIMARY KEY,
    session_id  UUID NOT NULL REFERENCES user_sessions (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,
    replaced_by UUID,
    CONSTRAINT ck_refresh_hash CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_dates CHECK
        (expires_at > created_at AND (used_at IS NULL OR
        (used_at >= created_at AND used_at < expires_at)) AND
        (revoked_at IS NULL OR revoked_at >= created_at)),
    CONSTRAINT ck_refresh_rotation CHECK
        (replaced_by IS NULL OR (used_at IS NOT NULL AND replaced_by <> id)),
    CONSTRAINT uq_refresh_session_token UNIQUE (session_id, id),
    CONSTRAINT fk_refresh_successor FOREIGN KEY (session_id, replaced_by)
        REFERENCES refresh_tokens (session_id, id) DEFERRABLE INITIALLY DEFERRED
);

-- Consume the previous token before inserting its successor in the same transaction.
CREATE UNIQUE INDEX uq_refresh_current ON refresh_tokens (session_id)
    WHERE used_at IS NULL AND revoked_at IS NULL;

--rollback DROP TABLE refresh_tokens;
