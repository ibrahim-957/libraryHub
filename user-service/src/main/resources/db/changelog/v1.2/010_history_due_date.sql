--liquibase formatted sql
--changeset ibrahim:010
-- Leave historical deadlines unknown until supplied by Book Service.
ALTER TABLE borrow_history ADD COLUMN due_date DATE;
--rollback ALTER TABLE borrow_history DROP COLUMN due_date;
