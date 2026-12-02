package ar.edu.utn.frba.ddsi.front.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableRabbit
@EnableScheduling
public class LiveLogisticaRabbitConfig {

    public static final String EXCHANGE = "logistica.eventos.exchange";
    public static final String QUEUE = "front.live.logistica.events";
    public static final String ROUTING_KEY = "logistica.evento";

    @Bean
    TopicExchange liveLogisticaExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    Queue liveLogisticaQueue() {
        return QueueBuilder.nonDurable(QUEUE).autoDelete().build();
    }

    @Bean
    Binding liveLogisticaBinding(Queue liveLogisticaQueue, TopicExchange liveLogisticaExchange) {
        return BindingBuilder.bind(liveLogisticaQueue).to(liveLogisticaExchange).with(ROUTING_KEY);
    }
}
