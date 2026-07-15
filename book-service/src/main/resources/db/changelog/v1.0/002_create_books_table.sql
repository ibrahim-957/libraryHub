--changeset ibrahim:1
CREATE TABLE books
(
    id               BIGSERIAL    NOT NULL,
    title            VARCHAR(255) NOT NULL,
    author           VARCHAR(150) NOT NULL,
    isbn             VARCHAR(20)  NOT NULL,
    description      TEXT,
    category_id      BIGINT       NOT NULL,
    total_copies     INT          NOT NULL,
    available_copies INT          NOT NULL,
    published_year   INT,
    created_at       TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMP,
    is_active        BOOLEAN      NOT NULL DEFAULT true,
    CONSTRAINT pk_books PRIMARY KEY (id),
    CONSTRAINT uq_books_isbn UNIQUE (isbn),
    CONSTRAINT fk_books_category FOREIGN KEY (category_id) REFERENCES categories (id)
);