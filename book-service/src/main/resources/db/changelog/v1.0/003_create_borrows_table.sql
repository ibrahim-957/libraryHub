--changeset ibrahim:1
CREATE TABLE borrows
(
    id          BIGSERIAL   NOT NULL,
    book_id     BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    borrowed_at TIMESTAMP   NOT NULL DEFAULT now(),
    due_date    DATE        NOT NULL,
    returned_at TIMESTAMP,
    status      VARCHAR(20) NOT NULL DEFAULT 'BORROWED',
    CONSTRAINT pk_borrows PRIMARY KEY (id),
    CONSTRAINT fk_borrows_book FOREIGN KEY (book_id) REFERENCES books (id)
);

CREATE INDEX idx_borrows_user_id ON borrows (user_id);