package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.dto.evento.PayloadInicioRutaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.messaging.PublicadorEventosLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.parada.Parada;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class GestorRutas {

    private static final Logger log = LoggerFactory.getLogger(GestorRutas.class);

    @Value("${logistica.seguimiento.url-base:http://localhost:8080/seguimiento/}")
    private String urlBaseSeguimiento = "http://localhost:8080/seguimiento/";

    private final RepositorioRutas repoRutas;
    private final RepositorioItemEntrega repoItemEntrega;
    private final PublicadorEventosLogistica publicadorEventos;
    private final ObjectMapper objectMapper;

    public GestorRutas(RepositorioRutas repoRutas,
                       RepositorioItemEntrega repoItemEntrega,
                       PublicadorEventosLogistica publicadorEventos,
                       ObjectMapper objectMapper) {
        this.repoRutas = repoRutas;
        this.repoItemEntrega = repoItemEntrega;
        this.publicadorEventos = publicadorEventos;
        this.objectMapper = objectMapper;
    }

    /** Arma la URL de seguimiento de la ruta y publica su evento INICIO_RUTA. No cambia el estado
     * de la ruta ni de sus ítems. */
    public Ruta prepararInicioDeRuta(Ruta ruta) {
        String base = urlBaseSeguimiento.endsWith("/") ? urlBaseSeguimiento : urlBaseSeguimiento + "/";
        ruta.setUrlSeguimiento(base + ruta.getIdRuta());

        List<String> idsDonacion = ruta.obtenerTodosLosItems().stream()
                .map(item -> item.getIdDonacion().toString())
                .toList();

        PayloadInicioRutaDTO payload = new PayloadInicioRutaDTO(idsDonacion, ruta.getUrlSeguimiento());

        EventoLogistica evento = new EventoLogistica(
                "INICIO_RUTA", ruta.getIdRuta().toString(), LocalDateTime.now(), null);
        evento.setPayloadJson(serializar(payload));

        publicadorEventos.publicar(evento);
        return ruta;
    }

    /** Refresca los ítems embebidos en la ruta con la versión autoritativa de `item_entrega`. Si un ítem no está
     * en `item_entrega` se conserva la copia embebida. */
    public Ruta obtenerRutaActualizada(UUID idRuta) {
        Ruta ruta = repoRutas.findById(idRuta)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "No existe la ruta con id " + idRuta));

        if (ruta.getParadas() == null) {
            return ruta;
        }

        List<UUID> idsDonaciones = ruta.obtenerTodosLosItems()
                .stream()
                .map(ItemEntrega::getIdDonacion)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<UUID, ItemEntrega> itemsActualizados = idsDonaciones.isEmpty()
                ? Map.of()
                : repoItemEntrega.findAllById(idsDonaciones).stream().collect(Collectors.toMap(
                        ItemEntrega::getIdDonacion,
                        Function.identity(),
                        (unoAnterior, otro) -> unoAnterior
                ));

        for (Parada parada : ruta.getParadas()) {
            if (parada.getItems() == null) {
                continue;
            }

            List<ItemEntrega> itemsDeParada = parada.getItems().stream()
                    .map(itemEmbebido -> {
                        ItemEntrega actualizado = itemEmbebido.getIdDonacion() == null
                                ? null
                                : itemsActualizados.get(itemEmbebido.getIdDonacion());
                        if (actualizado == null) {
                            log.warn("La donación {} de la parada {} (ruta {}) no está en "
                                            + "item_entrega; se conserva la copia embebida (estado {})",
                                    itemEmbebido.getIdDonacion(), parada.getIdParada(), idRuta,
                                    itemEmbebido.getEstado());
                            return itemEmbebido;
                        }
                        return actualizado;
                    })
                    .collect(Collectors.toList());

            parada.setItems(itemsDeParada);
        }

        return ruta;
    }

    public void guardarItemsDeRuta(Ruta ruta) {
        if (ruta.getParadas() == null) {
            return;
        }
        for (Parada parada : ruta.getParadas()) {
            if (parada.getItems() != null) {
                parada.getItems().forEach(repoItemEntrega::save);
            }
        }
    }

    public void eliminarItemSiExiste(UUID idDonacion) {
        if (repoItemEntrega.existsById(idDonacion)) {
            repoItemEntrega.deleteById(idDonacion);
        }
    }

    public void sincronizarItem(Ruta ruta, ItemEntrega item) {
        if (ruta == null || ruta.getParadas() == null) {
            return;
        }

        for (Parada parada : ruta.getParadas()) {
            if (parada.getItems() == null) {
                continue;
            }
            for (ItemEntrega itemDeRuta : parada.getItems()) {
                if (item.getIdDonacion().equals(itemDeRuta.getIdDonacion())) {
                    itemDeRuta.setEstado(item.getEstado());
                    itemDeRuta.setFotoComprobante(item.getFotoComprobante());
                    itemDeRuta.setFotoRecepcion(item.getFotoRecepcion());
                    itemDeRuta.setFechaCambioEstado(item.getFechaCambioEstado());
                    itemDeRuta.setEventos(item.getEventos() == null
                            ? new ArrayList<>()
                            : new ArrayList<>(item.getEventos()));
                }
            }
        }

        repoRutas.save(ruta);
    }

    private String serializar(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            throw new IllegalStateException("Error serializando payload de evento de logística: "
                    + e.getMessage(), e);
        }
    }
}
