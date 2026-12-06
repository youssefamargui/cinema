package fr.cineresa.notifications.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationRabbitConfiguration {
    public static final String EXCHANGE = "cineresa.notifications";
    public static final String DEAD_LETTER_EXCHANGE = "cineresa.notifications.dlx";
    public static final String DEAD_LETTER_QUEUE = "cineresa.notifications.dead";
    public static final String CONFIRMED_QUEUE = "cineresa.notifications.confirmed";
    public static final String CANCELLED_QUEUE = "cineresa.notifications.cancelled";
    public static final String REFUNDED_QUEUE = "cineresa.notifications.refunded";
    public static final String DEAD_LETTER_ROUTING_KEY = "notifications.dead";

    @Bean
    TopicExchange notificationExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    DirectExchange notificationDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    Queue confirmedNotificationsQueue() {
        return deadLetterQueue(CONFIRMED_QUEUE);
    }

    @Bean
    Queue cancelledNotificationsQueue() {
        return deadLetterQueue(CANCELLED_QUEUE);
    }

    @Bean
    Queue refundedNotificationsQueue() {
        return deadLetterQueue(REFUNDED_QUEUE);
    }

    @Bean
    Queue notificationDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding confirmedNotificationsBinding(@Qualifier("confirmedNotificationsQueue") Queue queue,
                                          TopicExchange notificationExchange) {
        return BindingBuilder.bind(queue)
                .to(notificationExchange).with("reservation.confirmed");
    }

    @Bean
    Binding cancelledNotificationsBinding(@Qualifier("cancelledNotificationsQueue") Queue queue,
                                          TopicExchange notificationExchange) {
        return BindingBuilder.bind(queue)
                .to(notificationExchange).with("reservation.cancelled");
    }

    @Bean
    Binding refundedNotificationsBinding(@Qualifier("refundedNotificationsQueue") Queue queue,
                                         TopicExchange notificationExchange) {
        return BindingBuilder.bind(queue)
                .to(notificationExchange).with("payment.refunded");
    }

    @Bean
    Binding notificationDeadLetterBinding(@Qualifier("notificationDeadLetterQueue") Queue queue,
                                          DirectExchange notificationDeadLetterExchange) {
        return BindingBuilder.bind(queue)
                .to(notificationDeadLetterExchange).with(DEAD_LETTER_ROUTING_KEY);
    }

    private Queue deadLetterQueue(String name) {
        return QueueBuilder.durable(name)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DEAD_LETTER_ROUTING_KEY)
                .build();
    }
}
