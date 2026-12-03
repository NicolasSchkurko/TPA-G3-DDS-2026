package ar.edu.utn.frba.ddsi.front.config;

import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;

import org.springframework.amqp.rabbit.listener.ObservableListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.SmartInitializingSingleton;


import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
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

    @Bean
    public RabbitTemplateCustomizer habilitarObservacionDelTemplate() {
        return template -> template.setObservationEnabled(true);
    }

    /** Habilita spans de consumer en los contenedores de listeners (Spring AMQP 3.1). */
    @Bean
    SmartInitializingSingleton habilitarObservacionDeContenedores(RabbitListenerEndpointRegistry registry) {
        return () -> registry.getListenerContainers().forEach(container -> {
            if (container instanceof ObservableListenerContainer observable) {
                observable.setObservationEnabled(true);
            }
        });
    }

    @Bean(name = "rabbitListenerContainerFactory")
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory) {
        ObservacionListenerContainerFactory factory = new ObservacionListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        return factory;
    }

    /** Activa la observación del contenedor antes de su inicialización (Spring AMQP 3.1). */
    static class ObservacionListenerContainerFactory extends SimpleRabbitListenerContainerFactory {
        @Override
        protected SimpleMessageListenerContainer createContainerInstance() {
            SimpleMessageListenerContainer container = super.createContainerInstance();
            container.setObservationEnabled(true);
            return container;
        }
    }
}
