package az.libraryhub.user.messaging;

import az.libraryhub.user.logging.Correlation;
import az.libraryhub.user.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowEventConsumer {
    private final JdbcTemplate jdbc;

    @RabbitListener(queues = "${rabbitmq.queue}")
    @Transactional
    public void handleBorrowEvent(BorrowEvent event,
            @Header(value = Correlation.HEADER, required = false) String correlationId) {
        try (var ignored = new Correlation(correlationId)) {
            boolean returned = "RETURNED".equals(event.getEventType());
            if (event.getBorrowId() == null || event.getTimestamp() == null
                    || (!returned && !"BORROWED".equals(event.getEventType()))) {
                throw new IllegalArgumentException("Invalid borrowing event");
            }
            var borrowedAt = returned ? event.getBorrowedAt() : event.getTimestamp();
            if (borrowedAt == null) {
                // Old return messages have no creation timestamp. Never guess by user and book.
                int matched = jdbc.update("""
                        UPDATE borrow_history SET status='RETURNED', returned_at=coalesce(returned_at, ?)
                        WHERE borrow_id=? AND user_id=? AND book_id=?
                        """, event.getTimestamp(), event.getBorrowId(), event.getUserId(), event.getBookId());
                if (matched == 0) {
                    throw new IllegalStateException("Unmatched legacy return");
                }
            } else {
                // The loan ID is stable across deliveries. RETURNED is terminal even if it arrives first.
                int changed = jdbc.update("""
                        INSERT INTO borrow_history(borrow_id,user_id,book_id,book_title,borrowed_at,returned_at,status)
                        VALUES (?,?,?,?,?,?,?)
                        ON CONFLICT (borrow_id) DO UPDATE SET status='RETURNED', returned_at=excluded.returned_at
                        WHERE excluded.status='RETURNED' AND borrow_history.status <> 'RETURNED'
                        AND borrow_history.user_id=excluded.user_id AND borrow_history.book_id=excluded.book_id
                        """, event.getBorrowId(), event.getUserId(), event.getBookId(), event.getBookTitle(),
                        borrowedAt, returned ? event.getTimestamp() : null, event.getEventType());
                if (changed == 0) {
                    // A duplicate is safe only when the original loan belongs to the same borrower and book.
                    Boolean sameLoan = jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM borrow_history
                            WHERE borrow_id=? AND user_id=? AND book_id=?)
                            """, Boolean.class, event.getBorrowId(), event.getUserId(), event.getBookId());
                    if (!Boolean.TRUE.equals(sameLoan)) {
                        throw new IllegalStateException("Conflicting borrow event identity");
                    }
                }
            }
            log.atInfo().addKeyValue("operation", "BorrowEvent.received").log("Processed borrow event");
        }
    }
}
