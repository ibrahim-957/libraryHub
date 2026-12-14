package az.libraryhub.book.messaging;

import az.libraryhub.book.logging.Correlation;
import az.libraryhub.book.messaging.dto.UserDeactivatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserDeactivatedConsumer {
    private final StringRedisTemplate stringRedisTemplate;

    @Value("${jwt.expiration}")
    private long jwtExpirationMs;

    @RabbitListener(queues = "${rabbitmq.queue-deactivated}")
    public void handle(UserDeactivatedEvent event,
            @Header(value = Correlation.HEADER, required = false) String correlationId) {
        try (var scope = new Correlation(correlationId)) {
            log.atInfo().addKeyValue("operation", "UserDeactivatedEvent.received").log("Message received");
            process(event);
        }
    }

    private void process(UserDeactivatedEvent event) {
        try {
            String key = "denylist:user:" + event.getUserId();
            stringRedisTemplate.opsForValue().set(key, "1", Duration.ofMillis(jwtExpirationMs));
            log.info("User {} added to denylist, TTL={}ms", event.getUserId(), jwtExpirationMs);
        } catch (Exception ex) {
            log.error("Failed to write denylist entry for userId={}, dropping message: {}",
                    event.getUserId(), ex.getClass().getSimpleName());
        }
    }
}
