package az.libraryhub.user.messaging;

import az.libraryhub.user.messaging.dto.UserDeactivatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserEventProducer {
    private final RabbitTemplate rabbitTemplate;

    @Value("${rabbitmq.exchange}")
    private String exchange;

    @Value("${rabbitmq.routing-key-deactivated}")
    private String routingKeyDeactivated;

    public void publishUserDeactivated(UserDeactivatedEvent event) {
        log.atInfo().addKeyValue("operation", "UserDeactivated.publish").log("Publishing message");
        rabbitTemplate.convertAndSend(exchange, routingKeyDeactivated, event);
    }
}
