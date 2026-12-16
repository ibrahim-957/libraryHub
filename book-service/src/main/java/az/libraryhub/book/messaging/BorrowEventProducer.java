package az.libraryhub.book.messaging;

import az.libraryhub.book.logging.Correlation;
import az.libraryhub.book.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class BorrowEventProducer {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public void enqueue(BorrowEvent event) {
        UUID id = UUID.randomUUID();
        String correlation = Correlation.current();
        jdbc.update("""
                        INSERT INTO borrow_outbox(id, borrow_id, event_type, payload, correlation_id)
                        VALUES (?, ?, ?, CAST(? AS jsonb), ?)
                        """, id, event.getBorrowId(), event.getEventType(), mapper.writeValueAsString(event),
                correlation == null ? id.toString() : correlation);
        log.atDebug().addKeyValue("operation", "outbox.enqueued")
                .addKeyValue("event_id", id.toString()).addKeyValue("event_type", event.getEventType())
                .log("Borrow event queued in transaction");
    }
}
