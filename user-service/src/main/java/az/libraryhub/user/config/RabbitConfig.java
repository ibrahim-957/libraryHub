package az.libraryhub.user.config;

import az.libraryhub.user.config.properties.MessagingProperties;
import az.libraryhub.user.logging.Correlation;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class RabbitConfig {
    private static final String DLX_SUFFIX = ".dlx";
    private static final String DLQ_SUFFIX = ".dlq";

    private final MessagingProperties messaging;

    @Bean
    public TopicExchange libraryEventsExchange() {
        return new TopicExchange(messaging.exchange());
    }

    @Bean
    public Queue userBorrowQueue() {
        return QueueBuilder.durable(messaging.queue())
                .withArgument("x-dead-letter-exchange", messaging.queue() + DLX_SUFFIX)
                .build();
    }

    @Bean
    public Binding borrowedBinding(Queue userBorrowQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder
                .bind(userBorrowQueue)
                .to(libraryEventsExchange)
                .with(messaging.routingKeys().borrowed());
    }

    @Bean
    public Binding returnedBinding(Queue userBorrowQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder
                .bind(userBorrowQueue)
                .to(libraryEventsExchange)
                .with(messaging.routingKeys().returned());
    }

    @Bean
    public TopicExchange userBorrowDlx() {
        return new TopicExchange(messaging.queue() + DLX_SUFFIX);
    }

    @Bean
    public Queue userBorrowDlq() {
        return QueueBuilder.durable(messaging.queue() + DLQ_SUFFIX).build();
    }

    @Bean
    public Binding deadLetterBinding(Queue userBorrowDlq, TopicExchange userBorrowDlx) {
        return BindingBuilder
                .bind(userBorrowDlq)
                .to(userBorrowDlx)
                .with("#");
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        template.addBeforePublishPostProcessors(Correlation::propagate);
        return template;
    }
}
