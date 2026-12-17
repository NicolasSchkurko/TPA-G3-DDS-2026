package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.config.LogCtx;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.evento.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.messaging.PublicadorEventosLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.entidad.Entidad;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.UnidadDeMedida;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Dueño del ciclo de vida completo de {@link ItemEntrega}: alta desde el mensaje de integración y
 * transiciones de estado. No conoce rutas ni otros gestores de dominio; la sincronización con la
 * ruta la orquesta {@code EntregaService}.
 */
@Component
public class GestorEntregas {

    private static final Logger log = LoggerFactory.getLogger(GestorEntregas.class);
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final RepositorioItemEntrega repoItemEntrega;
    private final GestorCatalogoUbicaciones gestorCatalogoUbicaciones;
    private final PublicadorEventosLogistica publicadorEventos;
    private final ObjectMapper objectMapper;

    public GestorEntregas(RepositorioItemEntrega repoItemEntrega,
                          GestorCatalogoUbicaciones gestorCatalogoUbicaciones,
                          PublicadorEventosLogistica publicadorEventos,
                          ObjectMapper objectMapper) {
        this.repoItemEntrega = repoItemEntrega;
        this.gestorCatalogoUbicaciones = gestorCatalogoUbicaciones;
        this.publicadorEventos = publicadorEventos;
        this.objectMapper = objectMapper;
    }

    // --- Alta de entregas ---

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(EntregaDTO request) {
        validar(request);

        List<BienDTO> bienes = request.getDonacionResumen().getBienes();
        List<UUID> idsDonaciones = request.getDonacionResumen().getIdsDonaciones();
        Entidad entidadDestino = gestorCatalogoUbicaciones.resolverEntidad(request.getEntidadBeneficiaria());

        int registrados = 0;
        int repetidos = 0;

        for (int i = 0; i < bienes.size(); i++) {
            UUID idDonacion = idsDonaciones.get(i);
            if (repoItemEntrega.existsById(idDonacion)) {
                repetidos++;
                log.info("La donacion {} ya estaba registrada, el mensaje se repite y se omite", idDonacion);
                continue;
            }

            BienDTO bien = bienes.get(i);
            UnidadDeMedida unidad = mapearUnidadDeMedida(bien.getUnidadDeMedida());
            repoItemEntrega.save(new ItemEntrega(idDonacion, bien.getCantidad(), unidad, entidadDestino));
            registrados++;
        }

        log.info("Petición procesada: {} ítems registrados, {} repetidos omitidos", registrados, repetidos);
    }

    private void validar(EntregaDTO request) {
        if (request == null) {
            throw new IllegalArgumentException("La petición no puede ser nula");
        }
        if (request.getDonacionResumen() == null) {
            throw new IllegalArgumentException("La petición no trae el resumen de la donación");
        }
        if (request.getEntidadBeneficiaria() == null) {
            throw new IllegalArgumentException("La petición no trae la entidad beneficiaria");
        }

        List<BienDTO> bienes = request.getDonacionResumen().getBienes();
        List<UUID> idsDonaciones = request.getDonacionResumen().getIdsDonaciones();

        if (bienes == null) {
            throw new IllegalArgumentException("La lista de bienes de la donación no puede ser nula");
        }
        if (idsDonaciones == null) {
            throw new IllegalArgumentException("La lista de IDs de donaciones no puede ser nula");
        }
        if (bienes.size() != idsDonaciones.size()) {
            throw new IllegalArgumentException("La cantidad de bienes (" + bienes.size()
                    + ") no coincide con la cantidad de donaciones (" + idsDonaciones.size() + ")");
        }
    }

    private UnidadDeMedida mapearUnidadDeMedida(String unidadStr) {
        if (unidadStr == null) {
            throw new IllegalArgumentException("La unidad de medida no puede ser nula");
        }
        return switch (unidadStr.toUpperCase()) {
            case "UNIDADES", "UNIDAD" -> UnidadDeMedida.UNIDADES;
            case "KILOGRAMOS", "KG" -> UnidadDeMedida.KILOGRAMOS;
            case "LITROS", "L" -> UnidadDeMedida.LITROS;
            default -> throw new IllegalArgumentException("Unidad de medida no soportada: " + unidadStr);
        };
    }

    // --- Transiciones del ciclo de entrega ---

    @Transactional
    public ItemEntrega iniciarEntrega(UUID idDonacion) {
        ItemEntrega item = buscarItem(idDonacion);
        if (item.getEstado() != EstadoEntrega.PENDIENTE) {
            throw new IllegalStateException("Solo se puede iniciar una entrega pendiente (estado actual: "
                    + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.EN_CAMINO);
        EventoLogistica evento = new EventoLogistica(
                "ENTREGA_EN_CAMINO", idDonacion.toString(), LocalDateTime.now(), null);
        guardarEventoDeItem(item, evento);
        repoItemEntrega.save(item);
        log.info("Entrega en camino donacion={}", idDonacion);
        return item;
    }

    @Transactional
    public ItemEntrega confirmarRecepcion(UUID idDonacion, String foto) {
        if (faltaTexto(foto)) {
            throw new IllegalArgumentException("Se requiere una foto para confirmar la recepción.");
        }

        try (var ctx = LogCtx.de("accion", "confirmar-recepcion", "donacion", idDonacion)) {
            ItemEntrega item = buscarItem(idDonacion);
            if (item.getEstado() != EstadoEntrega.EN_CAMINO) {
                throw new IllegalStateException("No se puede confirmar la recepción: la donación "
                        + idDonacion + " no está en camino (estado actual: " + item.getEstado() + ").");
            }

            item.setFotoRecepcion(foto);
            item.getEstado().cambiarEstado(item, EstadoEntrega.RECIBIDA);
            EventoLogistica evento = new EventoLogistica(
                    "RECEPCION_CONFIRMADA", idDonacion.toString(), LocalDateTime.now(), null);
            guardarEventoDeItem(item, evento);
            repoItemEntrega.save(item);
            log.info("Recepción confirmada donacion={}", idDonacion);
            return item;
        }
    }

    @Transactional
    public ItemEntrega confirmar(UUID idDonacion, String foto, Camion camionAsignado) {
        if (faltaTexto(foto)) {
            throw new IllegalArgumentException("Se requiere una foto para confirmar la entrega.");
        }

        try (var ctx = LogCtx.de("accion", "confirmar-entrega", "donacion", idDonacion)) {
            ItemEntrega item = buscarItem(idDonacion);
            if (item.getEstado() != EstadoEntrega.RECIBIDA) {
                throw new IllegalStateException("La entidad debe confirmar la recepción antes de cerrar "
                        + "la entrega (estado actual: " + item.getEstado() + ").");
            }

            item.setFotoComprobante(foto);
            item.getEstado().cambiarEstado(item, EstadoEntrega.ENTREGADA);
            EventoLogistica evento = new EventoLogistica(
                    "ENTREGA_CONFIRMADA", idDonacion.toString(), LocalDateTime.now(), null);
            evento.setPayloadJson(serializar(payloadDatosEntrega(item, camionAsignado)));
            guardarEventoDeItem(item, evento);
            repoItemEntrega.save(item);
            log.info("Entrega confirmada donacion={}", idDonacion);
            return item;
        }
    }

    @Transactional
    public ItemEntrega marcarFallida(UUID idDonacion, String justificacion, Camion camionAsignado) {
        if (faltaTexto(justificacion)) {
            throw new IllegalArgumentException("Se requiere justificar el motivo por el cual falló la entrega.");
        }

        ItemEntrega item = buscarItem(idDonacion);
        if (item.getEstado() != EstadoEntrega.EN_CAMINO) {
            throw new IllegalStateException("No se puede registrar como fallida la entrega: la donación "
                    + idDonacion + " no está en camino (estado actual: " + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.NO_RECIBIDA);
        EventoLogistica evento = new EventoLogistica(
                "ENTREGA_FALLIDA", idDonacion.toString(), LocalDateTime.now(), justificacion);
        evento.setPayloadJson(serializar(payloadDatosEntrega(item, camionAsignado)));
        guardarEventoDeItem(item, evento);
        repoItemEntrega.save(item);
        log.info("Entrega fallida donacion={} motivo={}", idDonacion, justificacion);
        return item;
    }

    @Transactional
    public ItemEntrega reingresar(UUID idDonacion) {
        ItemEntrega item = buscarItem(idDonacion);
        if (item.getEstado() != EstadoEntrega.NO_RECIBIDA) {
            throw new IllegalStateException("Solo se puede reingresar a depósito una entrega en estado NO_RECIBIDA (estado actual: "
                    + item.getEstado() + ").");
        }
        return reingresarADeposito(item);
    }

    @Transactional
    public ItemEntrega reingresarADeposito(ItemEntrega item) {
        if (item.getEstado() != EstadoEntrega.NO_RECIBIDA && item.getEstado() != EstadoEntrega.EN_CAMINO) {
            throw new IllegalStateException("No se puede registrar reingreso a depósito: la donación "
                    + item.getIdDonacion() + " no está en camino ni no recibida (estado actual: "
                    + item.getEstado() + ").");
        }

        item.getEstado().cambiarEstado(item, EstadoEntrega.PENDIENTE);
        EventoLogistica evento = new EventoLogistica(
                "REINGRESO_DEPOSITO", item.getIdDonacion().toString(), LocalDateTime.now(), null);
        guardarEventoDeItem(item, evento);
        repoItemEntrega.save(item);
        log.info("Reingreso a depósito donacion={}", item.getIdDonacion());
        return item;
    }

    private void guardarEventoDeItem(ItemEntrega item, EventoLogistica evento) {
        // El historial completo vive en evento_logistica; el ítem solo conserva el último evento para
        // no crecer sin cota dentro del documento.
        List<EventoLogistica> eventos = item.getEventos();
        if (eventos == null) {
            eventos = new ArrayList<>();
            item.setEventos(eventos);
        }
        eventos.clear();
        eventos.add(evento);
        publicadorEventos.publicar(evento);
    }

    private PayloadEntregaDTO payloadDatosEntrega(ItemEntrega item, Camion camionAsignado) {
        LocalDateTime momento = item.getFechaCambioEstado();

        return new PayloadEntregaDTO(
                momento != null ? momento.format(FORMATO_FECHA) : null,
                momento != null ? momento.format(FORMATO_HORA) : null,
                camionAsignado != null ? camionAsignado.getPatente() : null,
                nombreChofer(camionAsignado)
        );
    }

    private String nombreChofer(Camion camionAsignado) {
        if (camionAsignado == null || camionAsignado.getChofer() == null) {
            return null;
        }
        return camionAsignado.getChofer().getNombre();
    }

    private String serializar(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Error serializando payload de evento de logística: " + e.getMessage(), e);
        }
    }

    private ItemEntrega buscarItem(UUID idDonacion) {
        return repoItemEntrega.findById(idDonacion)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Donación no encontrada con el ID proporcionado"));
    }

    private boolean faltaTexto(String elemento) {
        return elemento == null || elemento.trim().isEmpty();
    }
}
