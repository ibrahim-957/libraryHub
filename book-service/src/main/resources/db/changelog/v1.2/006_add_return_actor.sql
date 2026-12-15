--liquibase formatted sql
--changeset ibrahim:006
-- Existing returns have no recorded actor. User IDs belong to User Service.
ALTER TABLE borrows ADD COLUMN returned_by BIGINT;

--rollback ALTER TABLE borrows DROP COLUMN returned_by;
