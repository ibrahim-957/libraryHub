package az.libraryhub.book.messaging;

import az.libraryhub.book.messaging.dto.BorrowEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BorrowEventProducer {
    private final RabbitTemplate rabbitTemplate;

    @Value("${rabbitmq.exchange}")
    private String exchange;

    @Value("${rabbitmq.routing-key.borrow-created}")
    private String borrowCreatedKey;

    @Value("${rabbitmq.routing-key.borrow-returned}")
    private String borrowReturnedKey;

    public void publishBorrowCreated(BorrowEvent event) {
        log.atInfo().addKeyValue("operation", "BorrowCreated.publish").log("Publishing message");
        rabbitTemplate.convertAndSend(exchange, borrowCreatedKey, event);
    }

    public void publishBorrowReturned(BorrowEvent event) {
        log.atInfo().addKeyValue("operation", "BorrowReturned.publish").log("Publishing message");
        rabbitTemplate.convertAndSend(exchange, borrowReturnedKey, event);
    }
}
