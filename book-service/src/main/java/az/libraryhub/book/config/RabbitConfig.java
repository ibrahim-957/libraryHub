package az.libraryhub.book.config;

import com.fasterxml.jackson.databind.ObjectMapper;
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
    @Value("${rabbitmq.exchange}")
    private String exchange;

    @Value("${rabbitmq.routing-key-deactivated}")
    private String routingKeyDeactivated;

    @Value("${rabbitmq.queue-deactivated}")
    private String queueDeactivated;

    @Bean
    public TopicExchange libraryEventsExchange() {
        return new TopicExchange(exchange, true, false);
    }

    @Bean
    public Queue userDeactivatedQueue() {
        return QueueBuilder.durable(queueDeactivated).build();
    }

    @Bean
    public Binding userDeactivatedBinding(Queue userDeactivatedQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder.bind(userDeactivatedQueue)
                .to(libraryEventsExchange)
                .with(routingKeyDeactivated);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        return new Jackson2JsonMessageConverter(mapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(
            ConnectionFactory connectionFactory,
            MessageConverter jacksonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonMessageConverter);
        return template;
    }
}