--liquibase formatted sql
--changeset ibrahim:006
CREATE TABLE user_sessions
(
    id                UUID PRIMARY KEY,
    user_id           BIGINT NOT NULL REFERENCES users (id),
    device_name       VARCHAR(255),
    ip_address        INET,
    user_agent        TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_used_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at        TIMESTAMPTZ NOT NULL,
    revoked_at        TIMESTAMPTZ,
    revocation_reason VARCHAR(50),
    CONSTRAINT ck_session_lifetime CHECK
        (created_at <= last_used_at AND last_used_at < expires_at),
    CONSTRAINT ck_session_revocation CHECK
        ((revoked_at IS NULL) = (revocation_reason IS NULL) AND revoked_at >= created_at)
);

CREATE INDEX idx_sessions_user ON user_sessions (user_id, expires_at);
CREATE INDEX idx_sessions_expiry ON user_sessions (expires_at);

--rollback DROP TABLE user_sessions;
