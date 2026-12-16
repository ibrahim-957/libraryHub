package az.libraryhub.book.messaging;

import az.libraryhub.book.config.properties.MessagingProperties;
import az.libraryhub.book.config.properties.OutboxProperties;
import az.libraryhub.book.logging.Correlation;
import az.libraryhub.book.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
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
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    private final MessagingProperties messaging;
    private final OutboxProperties outbox;

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay}")
    public void publishPending() {
        // Hold only one outbox row lock per confirmation, never a book or loan lock.
        for (int i = 0; i < outbox.batchSize() && !Thread.currentThread().isInterrupted(); i++) {
            try {
                if (!Boolean.TRUE.equals(transactions.execute(status -> publishOne()))) {
                    break;
                }
            } catch (RuntimeException ex) {
                try (var ignored = new Correlation(null)) {
                    log.atError().addKeyValue("operation", "scheduler.outbox.poll.failed")
                            .addKeyValue("error_type", ex.getClass().getSimpleName())
                            .log("Outbox transaction failed");
                }
                throw ex;
            }
        }
    }

    private boolean publishOne() {
        var rows = jdbc.query("""
                SELECT id, payload, correlation_id, attempts, event_type FROM borrow_outbox
                WHERE status = 'PENDING' AND next_attempt_at <= now()
                ORDER BY next_attempt_at, created_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new Pending(rs.getObject(1, UUID.class), rs.getString(2),
                rs.getString(3), rs.getInt(4), rs.getString(5)));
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
                boolean failed = attempt >= outbox.maxAttempts();
                jdbc.update("""
                                UPDATE borrow_outbox SET status=?, attempts=?, last_error=?,
                                    next_attempt_at=clock_timestamp() + ? * interval '1 millisecond'
                                WHERE id=?
                                """, failed ? "FAILED" : "PENDING", attempt, ex.getClass().getSimpleName(),
                        failed ? 0L : outbox.retryDelayMillis(attempt), row.id());
                (failed ? log.atError() : log.atWarn())
                        .addKeyValue("operation", failed ? "outbox.failed" : "outbox.retry")
                        .addKeyValue("event_id", row.id().toString()).addKeyValue("event_type", row.eventType())
                        .addKeyValue("retry_attempt", attempt).addKeyValue("error_type", ex.getClass().getSimpleName())
                        .log("Broker delivery failed");
                return false;
            }
            jdbc.update("""
                    UPDATE borrow_outbox SET status='PUBLISHED', attempts=attempts+1,
                        published_at=clock_timestamp(), last_error=NULL WHERE id=?
                    """, row.id());
            log.atInfo().addKeyValue("operation", "outbox.published")
                    .addKeyValue("event_id", row.id().toString()).addKeyValue("event_type", row.eventType())
                    .log("Broker confirmed delivery");
        }
        return true;
    }

    private void send(Pending row) throws Exception {
        BorrowEvent event = mapper.readValue(row.payload(), BorrowEvent.class);
        String key = switch (event.getEventType()) {
            case "BORROWED" -> messaging.routingKeys().borrowed();
            case "RETURNED" -> messaging.routingKeys().returned();
            default -> throw new IllegalArgumentException("Unknown borrow event");
        };
        // A fresh confirmation ID per attempt, a stable message ID across retries.
        CorrelationData confirmation = new CorrelationData();
        rabbit.convertAndSend(messaging.exchange(), key, event, message -> {
            message.getMessageProperties().setMessageId(row.id().toString());
            message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            return message;
        }, confirmation);
        var result = confirmation.getFuture().get(outbox.confirmationTimeout().toMillis(), TimeUnit.MILLISECONDS);
        if (!result.ack() || confirmation.getReturned() != null) {
            throw new IllegalStateException("Broker rejected or returned the message");
        }
    }

    @Scheduled(cron = "${app.outbox.cleanup-cron}")
    public void cleanPublished() {
        try (var ignored = new Correlation(null)) {
            long start = System.nanoTime();
            try {
                int removed = jdbc.update("""
                        DELETE FROM borrow_outbox WHERE status='PUBLISHED'
                        AND published_at < now() - ? * interval '1 day'
                        """, outbox.retentionDays());
                log.atInfo().addKeyValue("operation", "scheduler.outbox.completed")
                        .addKeyValue("affected_count", removed)
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Published event cleanup completed");
            } catch (RuntimeException ex) {
                log.atError().addKeyValue("operation", "scheduler.outbox.failed")
                        .addKeyValue("error_type", ex.getClass().getSimpleName())
                        .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start))
                        .log("Published event cleanup failed");
                throw ex;
            }
        }
    }

    private record Pending(UUID id, String payload, String correlation, int attempts, String eventType) {
    }
}
