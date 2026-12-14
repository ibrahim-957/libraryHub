--liquibase formatted sql
--changeset ibrahim:004
ALTER TABLE users
    ADD CONSTRAINT uq_users_username UNIQUE (username),
    ADD CONSTRAINT uq_users_email UNIQUE (email);

--rollback ALTER TABLE users DROP CONSTRAINT uq_users_email, DROP CONSTRAINT uq_users_username;
