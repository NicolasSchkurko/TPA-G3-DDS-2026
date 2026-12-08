package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.messaging.NotificacionRabbitPublisher;
import ar.edu.utn.frba.ddsi.donaciones.messaging.ProductorLogistica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.PublicacionPendiente;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.TipoPublicacion;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDePublicacionesPendientes;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Outbox durable de publicaciones a RabbitMQ. El patrón es el mismo que el de incentivos:
 * se persiste la fila en la transacción de negocio, se intenta publicar después del commit
 * y un job reintenta lo pendiente con lease y backoff si el broker está caído.
 */
@Service
public class GestorOutbox {

    private static final Logger log = LoggerFactory.getLogger(GestorOutbox.class);
    private static final long LEASE_SEGUNDOS = 60;
    private static final long RETRASO_BASE_SEGUNDOS = 30;
    private static final long RETRASO_MAXIMO_SEGUNDOS = 3600;
    private static final int MAX_POR_CICLO = 20;

    private final RepositorioDePublicacionesPendientes repositorio;
    private final ProductorLogistica productorLogistica;
    private final NotificacionRabbitPublisher notificacionPublisher;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiereNuevaTransaccion;

    public GestorOutbox(RepositorioDePublicacionesPendientes repositorio,
                        ProductorLogistica productorLogistica,
                        NotificacionRabbitPublisher notificacionPublisher,
                        ObjectMapper objectMapper,
                        PlatformTransactionManager transactionManager) {
        this.repositorio = repositorio;
        this.productorLogistica = productorLogistica;
        this.notificacionPublisher = notificacionPublisher;
        this.objectMapper = objectMapper;
        this.requiereNuevaTransaccion = new TransactionTemplate(transactionManager);
        this.requiereNuevaTransaccion.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Encola la publicación en la transacción del cambio de negocio (o en una propia). */
    @Transactional
    public UUID encolar(TipoPublicacion tipo, UUID idAgregado, Object payload) {
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar la publicación " + tipo, e);
        }
        PublicacionPendiente pendiente =
                new PublicacionPendiente(tipo, idAgregado, payloadJson, LocalDateTime.now());
        repositorio.save(pendiente);
        return pendiente.getId();
    }

    /** Intenta publicar una fila puntual sin propagar la falla (ya quedó persistida). */
    public void intentarAhora(UUID id) {
        try {
            PublicacionReclamada reclamada = requiereNuevaTransaccion.execute(
                    estado -> reclamarPorId(id, LocalDateTime.now()));
            if (reclamada != null) {
                publicar(reclamada);
            }
        } catch (Exception e) {
            log.warn("No se pudo procesar el intento inmediato de la publicación {}: {}",
                    id, e.getMessage());
        }
    }

    /** Reintenta lo pendiente; lo llama el scheduler. */
    public void procesarPendientes() {
        for (int procesadas = 0; procesadas < MAX_POR_CICLO; procesadas++) {
            PublicacionReclamada reclamada = requiereNuevaTransaccion.execute(
                    estado -> reclamarSiguiente(LocalDateTime.now()));
            if (reclamada == null) {
                return;
            }
            publicar(reclamada);
        }
    }

    private PublicacionReclamada reclamarSiguiente(LocalDateTime ahora) {
        return repositorio.buscarDisponibles(ahora, PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(pendiente -> reclamar(pendiente, ahora))
                .orElse(null);
    }

    private PublicacionReclamada reclamarPorId(UUID id, LocalDateTime ahora) {
        return repositorio.buscarPorIdDisponible(id, ahora)
                .map(pendiente -> reclamar(pendiente, ahora))
                .orElse(null);
    }

    private PublicacionReclamada reclamar(PublicacionPendiente pendiente, LocalDateTime ahora) {
        pendiente.reclamarHasta(ahora.plusSeconds(LEASE_SEGUNDOS));
        return new PublicacionReclamada(
                pendiente.getId(),
                pendiente.getTipo(),
                pendiente.getPayloadJson(),
                pendiente.getIntentos());
    }

    private void publicar(PublicacionReclamada reclamada) {
        try {
            switch (reclamada.tipo()) {
                case LOGISTICA_ENTREGA -> productorLogistica.publicarDonacionAsignada(
                        objectMapper.readValue(reclamada.payloadJson(), EntregaDTO.class));
                case NOTIFICACION -> notificacionPublisher.publicar(
                        objectMapper.readValue(reclamada.payloadJson(), NotificacionDTO.class));
                default -> throw new IllegalStateException(
                        "Tipo de publicación desconocido: " + reclamada.tipo());
            }
            requiereNuevaTransaccion.executeWithoutResult(
                    estado -> repositorio.deleteById(reclamada.id()));
            log.info("Publicación {} confirmada en el intento {}",
                    reclamada.tipo(), reclamada.intentos());
        } catch (Exception e) {
            requiereNuevaTransaccion.executeWithoutResult(
                    estado -> reintentar(reclamada.id(), LocalDateTime.now(), e.getMessage()));
            log.warn("No se pudo publicar {} en el intento {}; se reintentará: {}",
                    reclamada.tipo(), reclamada.intentos(), e.getMessage());
        }
    }

    private void reintentar(UUID id, LocalDateTime ahora, String error) {
        repositorio.findById(id).ifPresent(pendiente -> {
            int exponente = Math.min(Math.max(pendiente.getIntentos() - 1, 0), 7);
            long espera = Math.min(RETRASO_BASE_SEGUNDOS * (1L << exponente),
                    RETRASO_MAXIMO_SEGUNDOS);
            pendiente.reintentarEn(ahora.plusSeconds(espera), error);
        });
    }

    /** Fila reclamada, lista para publicarse fuera de la transacción de base de datos. */
    public record PublicacionReclamada(UUID id,
                                       TipoPublicacion tipo,
                                       String payloadJson,
                                       int intentos) {
    }
}
