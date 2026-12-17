package ar.edu.utn.frba.ddsi.donaciones.messaging;

import ar.edu.utn.frba.ddsi.donaciones.config.CorrelacionAmqp;
import ar.edu.utn.frba.ddsi.donaciones.config.RabbitMQConfig;
import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.EventoLogisticaDTO;
import ar.edu.utn.frba.ddsi.donaciones.exceptions.EventoYaProcesadoException;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.administrador.Administrador;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeAdministradores;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeEventosProcesados;
import ar.edu.utn.frba.ddsi.donaciones.services.EventosLogisticaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/** Consume los eventos de logística y dispara las notificaciones del dominio. La deduplicación durable vive
 * en eventos_logistica_procesados: una fila por evento. */
@Component
public class EventosListener {

    private static final Logger log = LoggerFactory.getLogger(EventosListener.class);

    private final RepositorioDeAdministradores repoAdministradores;
    private final RepositorioDeEventosProcesados repoEventosProcesados;
    private final EventosLogisticaService eventosLogisticaService;

    public EventosListener(
            RepositorioDeAdministradores repoAdministradores,
            RepositorioDeEventosProcesados repoEventosProcesados,
            EventosLogisticaService eventosLogisticaService
    ) {
        this.repoAdministradores = repoAdministradores;
        this.repoEventosProcesados = repoEventosProcesados;
        this.eventosLogisticaService = eventosLogisticaService;
    }

    @RabbitListener(queues = RabbitMQConfig.COLA_EVENTOS)
    public void recibirEvento(
            EventoLogisticaDTO evento,
            @Header(name = CorrelacionAmqp.HEADER, required = false) String requestId) {
        CorrelacionAmqp.abrirContexto(requestId);
        try {
            this.procesar(evento);
        } finally {
            CorrelacionAmqp.cerrarContexto();
        }
    }

    private void procesar(EventoLogisticaDTO evento) {
        if (evento == null || evento.getId() == null) {
            log.warn("LLEGA un evento sin id, se descarta");
            return;
        }

        long idEvento = evento.getId();

        // Camino rápido: redelivery de un evento ya confirmado. El reclamo atómico dentro
        // de procesarEvento cubre la carrera entre réplicas; esto solo evita abrir una
        // transacción (y consultar administradores) para un evento que ya sabemos visto.
        if (repoEventosProcesados.existe(idEvento)) {
            log.debug("El evento {} ya estaba procesado, se ignora", idEvento);
            return;
        }

        List<MedioDeContacto> contactosAdmins = List.of();
        if ("ENTREGA_FALLIDA".equals(evento.getTipoEvento())) {
            contactosAdmins = repoAdministradores.obtenerTodos()
                    .stream()
                    .map(Administrador::getContacto)
                    .filter(java.util.Objects::nonNull)
                    .collect(Collectors.toList());
        }

        try {
            eventosLogisticaService.procesarEvento(evento, contactosAdmins);
        } catch (EventoYaProcesadoException yaProcesado) {
            // Otra réplica (o una entrega anterior) reclamó el evento antes que nosotros:
            // confirmar el mensaje evita que el retry lo procese otra vez.
            log.info("El evento {} ya fue procesado por otra instancia, se ignora", idEvento);
            return;
        } catch (RuntimeException error) {
            // El reclamo se hizo dentro de la transacción del servicio y el rollback lo deshizo: la próxima entrega puede
            // reprocesar el evento. La excepción se propaga y el mecanismo de reintentos la vuelve a intentar (hasta el
            // límite configurado); si agota los intentos el broker la descarta sin reenviar.
            log.error("No se pudo procesar el evento {}: {}",
                    idEvento, error.getMessage(), error);
            throw error;
        }

        log.info("Evento {} procesado", idEvento);
    }
}
