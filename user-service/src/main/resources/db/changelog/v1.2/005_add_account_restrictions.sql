--liquibase formatted sql
--changeset ibrahim:005
-- Existing inactive accounts may have no recorded administrator or reason.
ALTER TABLE users
    ADD COLUMN suspended_until TIMESTAMPTZ,
    ADD COLUMN ban_reason VARCHAR(500),
    ADD COLUMN banned_at TIMESTAMPTZ,
    ADD COLUMN banned_by BIGINT REFERENCES users (id),
    ADD CONSTRAINT ck_users_suspension CHECK (
        suspended_until IS NULL OR
        (is_active AND banned_at IS NOT NULL AND suspended_until > banned_at)
    );

--rollback ALTER TABLE users DROP CONSTRAINT ck_users_suspension, DROP COLUMN banned_by, DROP COLUMN banned_at, DROP COLUMN ban_reason, DROP COLUMN suspended_until;
