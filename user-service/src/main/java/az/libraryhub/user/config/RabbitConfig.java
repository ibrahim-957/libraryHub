package az.libraryhub.user.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {
    private static final String DLX_SUFFIX = ".dlx";
    private static final String DLQ_SUFFIX = ".dlq";

    @Value("${rabbitmq.exchange}")
    private String exchangeName;

    @Value("${rabbitmq.queue}")
    private String queueName;

    @Value("${rabbitmq.routing-key-borrowed}")
    private String routingKeyBorrowed;

    @Value("${rabbitmq.routing-key-returned}")
    private String routingKeyReturned;

    @Bean
    public TopicExchange libraryEventsExchange() {
        return new TopicExchange(exchangeName);
    }

    @Bean
    public Queue userBorrowQueue() {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", queueName + DLX_SUFFIX)
                .build();
    }

    @Bean
    public Binding borrowedBinding(Queue userBorrowQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder
                .bind(userBorrowQueue)
                .to(libraryEventsExchange)
                .with(routingKeyBorrowed);
    }

    @Bean
    public Binding returnedBinding(Queue userBorrowQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder
                .bind(userBorrowQueue)
                .to(libraryEventsExchange)
                .with(routingKeyReturned);
    }

    @Bean
    public TopicExchange userBorrowDlx() {
        return new TopicExchange(queueName + DLX_SUFFIX);
    }

    @Bean
    public Queue userBorrowDlq() {
        return QueueBuilder.durable(queueName + DLQ_SUFFIX).build();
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
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        return template;
    }
}
