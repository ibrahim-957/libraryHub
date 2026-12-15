--liquibase formatted sql
--changeset ibrahim:009
-- Pre-migration history has local IDs that cannot be assumed to match Book Service.
ALTER TABLE borrow_history ADD COLUMN borrow_id BIGINT UNIQUE;
--rollback ALTER TABLE borrow_history DROP COLUMN borrow_id;
