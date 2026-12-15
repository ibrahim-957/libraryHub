package az.libraryhub.book.messaging;

import az.libraryhub.book.logging.Correlation;
import az.libraryhub.book.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPublisher {
    private static final int MAX_ATTEMPTS = 5;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;

    @Value("${rabbitmq.exchange}")
    private String exchange;
    @Value("${rabbitmq.routing-key.borrow-created}")
    private String createdKey;
    @Value("${rabbitmq.routing-key.borrow-returned}")
    private String returnedKey;

    private record Pending(UUID id, String payload, String correlation, int attempts) {}

    @Scheduled(fixedDelayString = "${outbox.poll-ms:1000}")
    public void publishPending() {
        // Hold only one outbox row lock per confirmation, never a book or loan lock.
        for (int i = 0; i < 20 && !Thread.currentThread().isInterrupted(); i++) {
            if (!Boolean.TRUE.equals(transactions.execute(status -> publishOne()))) {
                break;
            }
        }
    }

    private boolean publishOne() {
        var rows = jdbc.query("""
                SELECT id, payload, correlation_id, attempts FROM borrow_outbox
                WHERE status = 'PENDING' AND next_attempt_at <= now()
                ORDER BY next_attempt_at, created_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2),
                rs.getString(3), rs.getInt(4)));
        if (rows.isEmpty()) {
            return false;
        }
        Pending row = rows.getFirst();
        try (var ignored = new Correlation(row.correlation())) {
            try {
                send(row);
            } catch (Exception ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                int attempt = row.attempts() + 1;
                boolean failed = attempt >= MAX_ATTEMPTS;
                jdbc.update("""
                        UPDATE borrow_outbox SET status=?, attempts=?, last_error=?,
                            next_attempt_at=clock_timestamp() + ? * interval '1 second'
                        WHERE id=?
                        """, failed ? "FAILED" : "PENDING", attempt, ex.getClass().getSimpleName(),
                        5L << (attempt - 1), row.id());
                (failed ? log.atError() : log.atWarn())
                        .addKeyValue("operation", failed ? "Outbox.failed" : "Outbox.retry")
                        .log("Event {} attempt {} failed: {}", row.id(), attempt, ex.getClass().getSimpleName());
                return false;
            }
            jdbc.update("""
                    UPDATE borrow_outbox SET status='PUBLISHED', attempts=attempts+1,
                        published_at=clock_timestamp(), last_error=NULL WHERE id=?
                    """, row.id());
            log.atInfo().addKeyValue("operation", "Outbox.published").log("Published event {}", row.id());
        }
        return true;
    }

    private void send(Pending row) throws Exception {
        BorrowEvent event = mapper.readValue(row.payload(), BorrowEvent.class);
        String key = switch (event.getEventType()) {
            case "BORROWED" -> createdKey;
            case "RETURNED" -> returnedKey;
            default -> throw new IllegalArgumentException("Unknown borrow event");
        };
        // A fresh confirmation ID per attempt, a stable message ID across retries.
        CorrelationData confirmation = new CorrelationData();
        rabbit.convertAndSend(exchange, key, event, message -> {
            message.getMessageProperties().setMessageId(row.id().toString());
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
        }, confirmation);
        var result = confirmation.getFuture().get(5, TimeUnit.SECONDS);
        if (!result.ack() || confirmation.getReturned() != null) {
            throw new IllegalStateException("Broker rejected or returned the message");
        }
    }

    @Scheduled(cron = "0 0 * * * *")
    public void cleanPublished() {
        jdbc.update("""
                DELETE FROM borrow_outbox WHERE status='PUBLISHED'
                AND published_at < now() - interval '7 days'
                """);
    }
}
