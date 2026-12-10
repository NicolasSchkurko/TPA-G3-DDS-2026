package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.dto.evento.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.evento.PayloadInicioRutaDTO;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioEventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.messaging.ProductorEventosLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Publica los eventos de logística: inicio de ruta/entrega, recepción, entrega confirmada,
 * entrega fallida y reingreso.
 */
@Component
public class GestorPublicacionEventos {
    private static final Logger log = LoggerFactory.getLogger(GestorPublicacionEventos.class);

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");

    @Value("${logistica.seguimiento.url-base:http://localhost:8080/seguimiento/}")
    private String urlBaseSeguimiento = "http://localhost:8080/seguimiento/";

    private final RepositorioEventoLogistica repoEventos;
    private final RepositorioItemEntrega repoItemEntrega;
    private final ObjectMapper objectMapper;
    private final ProductorEventosLogistica productorEventos;

    public GestorPublicacionEventos(RepositorioEventoLogistica repoEventos,
                                    RepositorioItemEntrega repoItemEntrega,
                                    ObjectMapper objectMapper,
                                    ProductorEventosLogistica productorEventos) {
        this.repoEventos = repoEventos;
        this.repoItemEntrega = repoItemEntrega;
        this.objectMapper = objectMapper;
        this.productorEventos = productorEventos;
    }

    public Ruta publicarInicioRuta(Ruta ruta) {
        String base = urlBaseSeguimiento.endsWith("/") ? urlBaseSeguimiento : urlBaseSeguimiento + "/";
        ruta.setUrlSeguimiento(base + ruta.getIdRuta());

        List<String> idsDonacion = ruta.obtenerTodosLosItems().stream()
                .map(item -> item.getIdDonacion().toString())
                .toList();

        PayloadInicioRutaDTO payload = new PayloadInicioRutaDTO(idsDonacion, ruta.getUrlSeguimiento());

        EventoLogistica evento = new EventoLogistica(
                "INICIO_RUTA", ruta.getIdRuta().toString(), LocalDateTime.now(), null
        );
        evento.setPayloadJson(serializar(payload));

        repoEventos.save(evento);
        publicarAlCommit(evento);

        return ruta;
    }

    public ItemEntrega publicarInicioEntrega(ItemEntrega item) {
        if (item.getEstado() != EstadoEntrega.PENDIENTE) {
            throw new IllegalStateException("Solo se puede iniciar una entrega pendiente (estado actual: "
                    + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.EN_CAMINO);
        EventoLogistica evento = new EventoLogistica(
                "ENTREGA_EN_CAMINO", item.getIdDonacion().toString(), LocalDateTime.now(), null
        );
        guardarEventoDeItem(item, evento);
        return item;
    }

    public ItemEntrega publicarRecepcionConfirmada(ItemEntrega item, String foto) {
        if (item.getEstado() != EstadoEntrega.EN_CAMINO) {
            throw new IllegalStateException("No se puede confirmar la recepción: la donación "
                    + item.getIdDonacion() + " no está en camino (estado actual: " + item.getEstado() + ").");
        }

        item.setFotoRecepcion(foto);
        item.getEstado().cambiarEstado(item, EstadoEntrega.RECIBIDA);

        EventoLogistica evento = new EventoLogistica(
                "RECEPCION_CONFIRMADA", item.getIdDonacion().toString(), LocalDateTime.now(), null
        );
        guardarEventoDeItem(item, evento);
        return item;
    }

    public ItemEntrega publicarEntregaConfirmada(ItemEntrega item, Ruta ruta, String foto) {
        if (item.getEstado() != EstadoEntrega.RECIBIDA) {
            throw new IllegalStateException("La entidad debe confirmar la recepción antes de cerrar la entrega (estado actual: "
                    + item.getEstado() + ").");
        }

        item.setFotoComprobante(foto);
        item.getEstado().cambiarEstado(item, EstadoEntrega.ENTREGADA);

        EventoLogistica evento = new EventoLogistica(
                "ENTREGA_CONFIRMADA", item.getIdDonacion().toString(), LocalDateTime.now(), null
        );
        evento.setPayloadJson(serializar(payloadDatosEntrega(item, ruta)));

        guardarEventoDeItem(item, evento);
        return item;
    }

    public ItemEntrega publicarEntregaFallida(ItemEntrega item, Ruta ruta, String justificacion) {
        if (item.getEstado() != EstadoEntrega.EN_CAMINO) {
            throw new IllegalStateException("No se puede registrar como fallida la entrega: la donación "
                    + item.getIdDonacion() + " no está en camino (estado actual: " + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.NO_RECIBIDA);

        EventoLogistica evento = new EventoLogistica(
                "ENTREGA_FALLIDA", item.getIdDonacion().toString(), LocalDateTime.now(), justificacion
        );
        evento.setPayloadJson(serializar(payloadDatosEntrega(item, ruta)));

        guardarEventoDeItem(item, evento);

        return item;
    }

    public ItemEntrega publicarReingresoDeposito(ItemEntrega item) {
        if (item.getEstado() != EstadoEntrega.NO_RECIBIDA && item.getEstado() != EstadoEntrega.EN_CAMINO) {
            throw new IllegalStateException("No se puede registrar reingreso a depósito: la donación "
                    + item.getIdDonacion() + " no está en camino ni no recibida (estado actual: " + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.PENDIENTE);

        EventoLogistica evento = new EventoLogistica(
                "REINGRESO_DEPOSITO", item.getIdDonacion().toString(), LocalDateTime.now(), null
        );

        guardarEventoDeItem(item, evento);
        repoItemEntrega.save(item);
        return item;
    }

    private void guardarEventoDeItem(ItemEntrega item, EventoLogistica evento) {
        repoEventos.save(evento);
        // El historial completo vive en evento_logistica; el ítem solo conserva el último
        // evento para no crecer sin cota dentro del documento (punto 69).
        List<EventoLogistica> eventos = item.getEventos();
        if (eventos == null) {
            eventos = new ArrayList<>();
            item.setEventos(eventos);
        }
        eventos.clear();
        eventos.add(evento);
        publicarAlCommit(evento);
    }

    private void publicarAlCommit(EventoLogistica evento) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publicarProtegido(evento);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publicarProtegido(evento);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    log.warn("Transacción sin commit: el evento {} no se publica", evento.getTipoEvento());
                }
            }
        });
    }

    private void publicarProtegido(EventoLogistica evento) {
        try {
            productorEventos.publicar(evento);
        } catch (RuntimeException e) {
            log.error("No se pudo publicar el evento {} ({}); queda persistido en evento_logistica",
                    evento.getTipoEvento(), evento.getId(), e);
        }
    }

    private PayloadEntregaDTO payloadDatosEntrega(ItemEntrega item, Ruta ruta) {
        LocalDateTime momento = item.getFechaCambioEstado();

        return new PayloadEntregaDTO(
                momento != null ? momento.format(FORMATO_FECHA) : null,
                momento != null ? momento.format(FORMATO_HORA) : null,
                ruta.getCamionAsignado() != null ? ruta.getCamionAsignado().getPatente() : null,
                this.nombreChofer(ruta)
        );
    }

    private String nombreChofer(Ruta ruta) {
        if (ruta.getCamionAsignado() == null || ruta.getCamionAsignado().getChofer() == null) {
            return null;
        }
        return ruta.getCamionAsignado().getChofer().getNombre();
    }

    private String serializar(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Error serializando payload de evento de logística: " + e.getMessage(), e);
        }
    }
}
