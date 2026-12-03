package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ItemEntrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.Parada.Parada;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.Ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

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

    private final RepositorioRutas repoRutas;
    private final RepositorioItemEntrega repoItemEntrega;

    public GestorRutas(RepositorioRutas repoRutas, RepositorioItemEntrega repoItemEntrega) {
        this.repoRutas = repoRutas;
        this.repoItemEntrega = repoItemEntrega;
    }

    /**
     * Refresca los ítems embebidos en la ruta con la versión autoritativa de `item_entrega`.
     *
     * <p>Si un ítem no está en `item_entrega` se conserva la copia embebida. Antes se descartaba
     * (un {@code filter(Objects::nonNull)} sobre el resultado del lookup), y como los llamadores
     * guardan la ruta después — {@code RutaService.iniciarRuta} hace {@code repoRutas.save} —
     * esa pérdida se persistía: la parada quedaba vacía para siempre. El camino era real, porque
     * {@code terminarRuta} borra de `item_entrega` los ítems ya ENTREGADA vía
     * {@code eliminarItemSiExiste}. Una ruta sin ítems embebidos además rompe
     * {@code findFirstByParadasItemsIdDonacion}, que es como se resuelve la ruta al confirmar
     * una entrega.
     */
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
}
