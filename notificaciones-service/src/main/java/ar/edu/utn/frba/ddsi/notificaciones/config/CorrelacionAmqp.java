package ar.edu.utn.frba.ddsi.notificaciones.config;

import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lleva el {@code requestId} a traves de RabbitMQ.
 *
 * <p>Sobre HTTP ya lo propagan {@link RequestIdFilter} y {@link RequestIdInterceptor},
 * pero las integraciones entre servicios van por cola. Sin esto la correlacion se corta
 * justo en el salto entre servicios, que es el que uno necesita ver cuando algo falla.
 *
 * <p>Del lado del productor se engancha al {@code RabbitTemplate} autoconfigurado, asi
 * no hay que acordarse de agregar el header en cada publicacion ni tocar los productores
 * que ya pasan su propio {@code MessagePostProcessor} (los dos se aplican).
 *
 * <p>Del lado del consumidor cada listener abre y cierra el contexto a mano. Es mas
 * verboso que un advice, pero poner un advice en el container factory obliga a
 * reconstruir la cadena que Spring Boot ya armo con los reintentos y la DLQ, y romper eso
 * en silencio sale mucho mas caro que tres try/finally.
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
}
