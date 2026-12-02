package ar.edu.utn.frba.ddsi.notificaciones.config;

import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;

import org.springframework.amqp.rabbit.listener.ObservableListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.SmartInitializingSingleton;


import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lleva el requestId por RabbitMQ: el productor agrega el header y el listener abre/cierra
 * el contexto de log del consumo.
 */
@Configuration
public class CorrelacionAmqp {

    /** Equivalente AMQP de {@link RequestIdFilter#HEADER}; el prefijo {@code x-} es la convencion del repo. */
    public static final String HEADER = "x-request-id";

    /** Mismo criterio que el filtro HTTP: evita que un mensaje inyecte lineas en el log. */
    private static final Pattern FORMATO_VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Bean
    public RabbitTemplateCustomizer propagarRequestIdAlPublicar() {
        MessagePostProcessor agregarHeader = mensaje -> {
            String id = MDC.get(RequestIdFilter.MDC_KEY);
            if (id != null) {
                mensaje.getMessageProperties().setHeader(HEADER, id);
            }
            return mensaje;
        };
        return template -> template.addBeforePublishPostProcessors(agregarHeader);
    }

    /**
     * Abre el contexto de log de un mensaje consumido. Si el header no vino o vino con
     * basura se genera uno nuevo: un id propio sigue correlacionando las lineas de este
     * consumo entre si, que es mejor que dejarlas sueltas.
     */
    public static void abrirContexto(String idRecibido) {
        String id = idRecibido != null && FORMATO_VALIDO.matcher(idRecibido).matches()
                    ? idRecibido
                    : UUID.randomUUID().toString();
        MDC.put(RequestIdFilter.MDC_KEY, id);
    }

    public static void cerrarContexto() {
        MDC.remove(RequestIdFilter.MDC_KEY);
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
