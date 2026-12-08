package ar.edu.utn.frba.ddsi.donaciones.clients;

import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.TipoPublicacion;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorOutbox;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Publica las notificaciones por Rabbit (el enunciado exige integración asíncrona por cola
 * entre los servicios de dominio y el de notificaciones).
 *
 * <p>Pasa por la outbox durable: si el broker está caído, el mensaje queda persistido y se
 * reintenta con backoff. La operación de dominio nunca se corta por una falla del broker.
 */
@Service
public class NotificacionesClient {

    private static final Logger log = LoggerFactory.getLogger(NotificacionesClient.class);

    private final GestorOutbox gestorOutbox;

    public NotificacionesClient(GestorOutbox gestorOutbox) {
        this.gestorOutbox = gestorOutbox;
    }

    public void enviarNotificacion(NotificacionDTO dto) {
        try {
            UUID id = gestorOutbox.encolar(TipoPublicacion.NOTIFICACION, null, dto);
            gestorOutbox.intentarAhora(id);
            log.debug("Notificación encolada en la outbox ({})", id);
        } catch (RuntimeException error) {
            // Si ni siquiera se pudo persistir, la notificación se pierde; el resto del
            // flujo de negocio no se corta.
            log.error("No se pudo encolar la notificación: {}", error.getMessage(), error);
        }
    }
}
