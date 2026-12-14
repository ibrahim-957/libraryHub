--liquibase formatted sql
--changeset ibrahim:008
CREATE TABLE account_restriction_history
(
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users (id),
    admin_id        BIGINT NOT NULL REFERENCES users (id),
    action          VARCHAR(16) NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    suspended_until TIMESTAMPTZ,
    CONSTRAINT ck_restriction_action CHECK (action IN ('BAN', 'SUSPEND', 'UNBAN')),
    CONSTRAINT ck_restriction_reason CHECK (btrim(reason) <> ''),
    CONSTRAINT ck_restriction_duration CHECK (
        (action = 'SUSPEND') = (suspended_until IS NOT NULL)
        AND (suspended_until IS NULL OR suspended_until > created_at)
    )
);

CREATE INDEX idx_restriction_history_user ON account_restriction_history (user_id, created_at DESC);

--rollback DROP TABLE account_restriction_history;
