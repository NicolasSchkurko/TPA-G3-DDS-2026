package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Component
public class GestorCicloEntrega {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(GestorCicloEntrega.class);

    private final RepositorioItemEntrega repoItemEntrega;
    private final RepositorioRutas repoRutas;
    private final GestorPublicacionEventos gestorPublicacionEventos;
    private final GestorRutas gestorRutas;

    public GestorCicloEntrega(RepositorioItemEntrega repoItemEntrega,
                              RepositorioRutas repoRutas,
                              GestorPublicacionEventos gestorPublicacionEventos,
                              GestorRutas gestorRutas) {
        this.repoItemEntrega = repoItemEntrega;
        this.repoRutas = repoRutas;
        this.gestorPublicacionEventos = gestorPublicacionEventos;
        this.gestorRutas = gestorRutas;
    }

    @Transactional
    public ItemEntrega iniciarEntrega(UUID idDonacion) {
        ItemEntrega item = buscarItem(idDonacion);
        Ruta ruta = buscarRuta(idDonacion);
        if (ruta.getEstado() != EstadoRuta.EN_CURSO) {
            throw new IllegalStateException("Iniciá la ruta antes de marcar una entrega en camino.");
        }

        ItemEntrega actualizado = gestorPublicacionEventos.publicarInicioEntrega(item);
        repoItemEntrega.save(actualizado);
        gestorRutas.sincronizarItem(ruta, actualizado);
        log.info("Entrega en camino donacion={} ruta={}", idDonacion, ruta.getIdRuta());
        return actualizado;
    }

    @Transactional
    public ItemEntrega confirmarRecepcion(UUID idDonacion, String foto) {
        if (faltaTexto(foto)) {
            throw new IllegalArgumentException("Se requiere una foto para confirmar la recepción.");
        }

        try (var ctx = ar.edu.utn.frba.ddsi.logisticas.config.LogCtx.de(
                "accion", "confirmar-recepcion", "donacion", idDonacion)) {
            ItemEntrega item = buscarItem(idDonacion);
            ItemEntrega actualizado = gestorPublicacionEventos.publicarRecepcionConfirmada(item, foto);
            repoItemEntrega.save(actualizado);
            repoRutas.findFirstByParadasItemsIdDonacionAndEstado(idDonacion, EstadoRuta.EN_CURSO)
                    .ifPresent(ruta -> gestorRutas.sincronizarItem(ruta, actualizado));
            log.info("Recepción confirmada donacion={}", idDonacion);
            return actualizado;
        }
    }

    @Transactional
    public ItemEntrega confirmar(UUID idDonacion, String foto) {
        if (faltaTexto(foto)) {
            throw new IllegalArgumentException("Se requiere una foto para confirmar la entrega.");
        }

        try (var ctx = ar.edu.utn.frba.ddsi.logisticas.config.LogCtx.de(
                "accion", "confirmar-entrega", "donacion", idDonacion)) {
            ItemEntrega item = buscarItem(idDonacion);
            Ruta ruta = buscarRuta(idDonacion);
            ItemEntrega actualizado = gestorPublicacionEventos.publicarEntregaConfirmada(item, ruta, foto);
            repoItemEntrega.save(actualizado);
            gestorRutas.sincronizarItem(ruta, actualizado);
            log.info("Entrega confirmada donacion={} ruta={}", idDonacion, ruta.getIdRuta());
            return actualizado;
        }
    }

    @Transactional
    public ItemEntrega marcarFallida(UUID idDonacion, String justificacion) {
        if (faltaTexto(justificacion)) {
            throw new IllegalArgumentException("Se requiere justificar el motivo por el cual falló la entrega.");
        }

        ItemEntrega item = buscarItem(idDonacion);
        Ruta ruta = buscarRuta(idDonacion);
        ItemEntrega actualizado = gestorPublicacionEventos.publicarEntregaFallida(item, ruta, justificacion);
        repoItemEntrega.save(actualizado);
        gestorRutas.sincronizarItem(ruta, actualizado);
        log.info("Entrega fallida donacion={} ruta={} motivo={}", idDonacion, ruta.getIdRuta(), justificacion);
        return actualizado;
    }

    @Transactional
    public ItemEntrega reingresar(UUID idDonacion) {
        ItemEntrega item = buscarItem(idDonacion);
        if (item.getEstado() != EstadoEntrega.NO_RECIBIDA) {
            throw new IllegalStateException("Solo se puede reingresar a depósito una entrega en estado NO_RECIBIDA (estado actual: "
                    + item.getEstado() + ").");
        }

        ItemEntrega actualizado = gestorPublicacionEventos.publicarReingresoDeposito(item);
        repoItemEntrega.save(actualizado);
        repoRutas.findFirstByParadasItemsIdDonacionAndEstado(idDonacion, EstadoRuta.EN_CURSO)
                .ifPresent(ruta -> gestorRutas.sincronizarItem(ruta, actualizado));
        return actualizado;
    }

    private ItemEntrega buscarItem(UUID idDonacion) {
        return repoItemEntrega.findById(idDonacion)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Donación no encontrada con el ID proporcionado"));
    }

    private Ruta buscarRuta(UUID idDonacion) {
        return repoRutas.findFirstByParadasItemsIdDonacionAndEstado(idDonacion, EstadoRuta.EN_CURSO)
                .orElseThrow(() -> new IllegalStateException(
                        "La donación " + idDonacion + " no pertenece a una ruta en curso."));
    }

    private boolean faltaTexto(String elemento) {
        return elemento == null || elemento.trim().isEmpty();
    }
}
