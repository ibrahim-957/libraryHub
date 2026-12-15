--liquibase formatted sql
--changeset ibrahim:005
ALTER TABLE books
    ADD CONSTRAINT chk_books_inventory CHECK (
        total_copies >= 0 AND available_copies BETWEEN 0 AND total_copies
    );

--rollback ALTER TABLE books DROP CONSTRAINT chk_books_inventory;
