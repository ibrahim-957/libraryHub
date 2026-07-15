--changeset ibrahim:1
CREATE TABLE borrow_history
(
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    book_id     BIGINT       NOT NULL,
    book_title  VARCHAR(255) NOT NULL,
    borrowed_at TIMESTAMP    NOT NULL,
    returned_at TIMESTAMP,
    status      VARCHAR(20)  NOT NULL
);

ALTER TABLE borrow_history
    ADD CONSTRAINT fk_borrow_history_user
        FOREIGN KEY (user_id)
            REFERENCES users (id);

CREATE INDEX idx_borrow_history_user_id
    ON borrow_history (user_id);

CREATE INDEX idx_borrow_history_book_id
    ON borrow_history (book_id);