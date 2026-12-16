package az.libraryhub.user.messaging;

import az.libraryhub.user.logging.Correlation;
import az.libraryhub.user.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class BorrowEventConsumer {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    @RabbitListener(queues = "${app.messaging.queue}")
    public void handleBorrowEvent(BorrowEvent event,
                                  @Header(value = AmqpHeaders.MESSAGE_ID, required = false) String messageId,
                                  @Header(value = Correlation.HEADER, required = false) String correlationId) {
        try (var ignored = new Correlation(correlationId)) {
            String type = switch (String.valueOf(event.getEventType())) {
                case "BORROWED", "RETURNED" -> event.getEventType();
                default -> "UNKNOWN";
            };
            String id = safeEventId(messageId);
            log.atInfo().addKeyValue("operation", "borrow.event.received")
                    .addKeyValue("event_type", type).addKeyValue("event_id", id)
                    .log("Received borrow event");
            try {
                boolean changed = Boolean.TRUE.equals(transactions.execute(status -> apply(event)));
                var record = changed ? log.atInfo() : log.atDebug();
                record.addKeyValue("operation", changed ? "borrow.event.committed" : "borrow.event.duplicate")
                        .addKeyValue("event_type", type).addKeyValue("event_id", id)
                        .log(changed ? "Borrow history committed" : "Duplicate borrow event ignored");
            } catch (RuntimeException ex) {
                log.atError().addKeyValue("operation", "borrow.event.failed")
                        .addKeyValue("event_type", type).addKeyValue("event_id", id)
                        .addKeyValue("error_type", ex.getClass().getSimpleName())
                        .log("Borrow event processing failed");
                throw ex;
            }
        }
    }

    private String safeEventId(String id) {
        if (id == null) {
            return "unknown";
        }
        try {
            return UUID.fromString(id).toString();
        } catch (IllegalArgumentException ex) {
            return "unknown";
        }
    }

    private boolean apply(BorrowEvent event) {
        boolean returned = "RETURNED".equals(event.getEventType());
        if (event.getBorrowId() == null || event.getTimestamp() == null
                || (!returned && !"BORROWED".equals(event.getEventType()))) {
            throw new IllegalArgumentException("Invalid borrowing event");
        }
        var borrowedAt = returned ? event.getBorrowedAt() : event.getTimestamp();
        if (borrowedAt == null) {
            // Old return messages have no creation timestamp. Never guess by user and book.
            int matched = jdbc.update("""
                    UPDATE borrow_history SET status='RETURNED', returned_at=coalesce(returned_at, ?),
                           due_date=coalesce(due_date, ?)
                    WHERE borrow_id=? AND user_id=? AND book_id=?
                    """, event.getTimestamp(), event.getDueDate(), event.getBorrowId(), event.getUserId(), event.getBookId());
            if (matched == 0) {
                throw new IllegalStateException("Unmatched legacy return");
            }
        } else {
            // The loan ID is stable across deliveries. RETURNED is terminal even if it arrives first.
            int changed = jdbc.update("""
                            INSERT INTO borrow_history(borrow_id,user_id,book_id,book_title,borrowed_at,returned_at,status,due_date)
                            VALUES (?,?,?,?,?,?,?,?)
                            ON CONFLICT (borrow_id) DO UPDATE SET
                                status=CASE WHEN excluded.status='RETURNED' THEN 'RETURNED' ELSE borrow_history.status END,
                                returned_at=coalesce(borrow_history.returned_at, excluded.returned_at),
                                due_date=coalesce(borrow_history.due_date, excluded.due_date)
                            WHERE borrow_history.user_id=excluded.user_id AND borrow_history.book_id=excluded.book_id
                              AND ((excluded.status='RETURNED' AND borrow_history.status <> 'RETURNED')
                                OR (borrow_history.due_date IS NULL AND excluded.due_date IS NOT NULL))
                            """, event.getBorrowId(), event.getUserId(), event.getBookId(), event.getBookTitle(),
                    borrowedAt, returned ? event.getTimestamp() : null, event.getEventType(), event.getDueDate());
            if (changed == 0) {
                // A duplicate is safe only when the original loan belongs to the same borrower and book.
                Boolean sameLoan = jdbc.queryForObject("""
                        SELECT EXISTS (SELECT 1 FROM borrow_history
                        WHERE borrow_id=? AND user_id=? AND book_id=?)
                        """, Boolean.class, event.getBorrowId(), event.getUserId(), event.getBookId());
                if (!Boolean.TRUE.equals(sameLoan)) {
                    throw new IllegalStateException("Conflicting borrow event identity");
                }
                return false;
            }
        }
        return true;
    }
}
