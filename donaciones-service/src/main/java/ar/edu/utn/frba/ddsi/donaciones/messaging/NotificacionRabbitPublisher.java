package ar.edu.utn.frba.ddsi.donaciones.messaging;

import ar.edu.utn.frba.ddsi.donaciones.config.RabbitMQConfig;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/**
 * Publica una notificación en Rabbit. A diferencia del cliente viejo, propaga la falla:
 * la usa la outbox para saber si tiene que reintentar.
 */
@Component
public class NotificacionRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;

    public NotificacionRabbitPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publicar(NotificacionDTO dto) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_NOTIFICACIONES,
                RabbitMQConfig.RK_DONACION,
                dto);
    }
}
