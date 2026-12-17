package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.ActualizacionEntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienesDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorEntregas;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorRutas;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class EntregaService {

    private static final Logger log = LoggerFactory.getLogger(EntregaService.class);

    private final RepositorioItemEntrega repoItemEntrega;
    private final RepositorioRutas repoRutas;
    private final GestorEntregas gestorEntregas;
    private final GestorRutas gestorRutas;
    private final MeterRegistry metricas;
    private final Counter entregasAsignadas;

    public EntregaService(RepositorioItemEntrega repoItemEntrega,
                          RepositorioRutas repoRutas,
                          GestorEntregas gestorEntregas,
                          GestorRutas gestorRutas,
                          MeterRegistry metricas) {
        this.repoItemEntrega = repoItemEntrega;
        this.repoRutas = repoRutas;
        this.gestorEntregas = gestorEntregas;
        this.gestorRutas = gestorRutas;
        this.metricas = metricas;
        this.entregasAsignadas = Counter.builder("tpa.entregas.asignadas")
                .description("Donaciones registradas para entrega")
                .register(metricas);
    }

    public Page<BienDTO> findAll(Pageable pageable) {
        return repoItemEntrega.findAll(pageable).map(item -> new BienDTO().aplicar(item));
    }

    public BienDTO findById(UUID id) {
        Optional<ItemEntrega> item = repoItemEntrega.findById(id);
        if (item.isEmpty()) {
            throw new RecursoNoEncontradoException("Entrega no encontrada");
        }
        return new BienDTO().aplicar(item.get());
    }

    public void delete(UUID id) {
        if (!repoItemEntrega.existsById(id)) {
            throw new RecursoNoEncontradoException("Entrega no encontrada");
        }
        repoItemEntrega.deleteById(id);
    }

    public void procesarPeticion(EntregaDTO request) {
        gestorEntregas.registrar(request);
        entregasAsignadas.increment();
    }

    @Transactional
    public void actualizarEstado(UUID idDonacion, ActualizacionEntregaDTO request) {
        if (request == null || request.getEstado() == null) {
            throw new IllegalArgumentException("El estado no puede ser nulo");
        }

        String estado = request.getEstado().toUpperCase();
        switch (estado) {
            case "EN_CAMINO" -> {
                Ruta ruta = buscarRutaEnCurso(idDonacion);
                ItemEntrega item = gestorEntregas.iniciarEntrega(idDonacion);
                gestorRutas.sincronizarItem(ruta, item);
                log.info("Entrega en camino donacion={} ruta={}", idDonacion, ruta.getIdRuta());
            }
            case "RECIBIDA" -> {
                ItemEntrega item = gestorEntregas.confirmarRecepcion(idDonacion, request.getFotoUrl());
                sincronizarConRutaEnCurso(idDonacion, item);
                log.info("Recepción confirmada donacion={}", idDonacion);
            }
            case "ENTREGADA" -> {
                Ruta ruta = buscarRutaEnCurso(idDonacion);
                ItemEntrega item = gestorEntregas.confirmar(idDonacion, request.getFotoUrl(),
                        ruta.getCamionAsignado());
                gestorRutas.sincronizarItem(ruta, item);
                log.info("Entrega confirmada donacion={} ruta={}", idDonacion, ruta.getIdRuta());
            }
            case "NO_RECIBIDA" -> {
                Ruta ruta = buscarRutaEnCurso(idDonacion);
                ItemEntrega item = gestorEntregas.marcarFallida(idDonacion, request.getJustificacion(),
                        ruta.getCamionAsignado());
                gestorRutas.sincronizarItem(ruta, item);
                log.info("Entrega fallida donacion={} ruta={} motivo={}", idDonacion, ruta.getIdRuta(),
                        request.getJustificacion());
            }
            case "PENDIENTE" -> {
                ItemEntrega item = gestorEntregas.reingresar(idDonacion);
                sincronizarConRutaEnCurso(idDonacion, item);
            }
            default -> throw new IllegalArgumentException(
                    "Estado no válido. Use EN_CAMINO, RECIBIDA, ENTREGADA, NO_RECIBIDA o PENDIENTE.");
        }
        // El tag queda acotado a los estados válidos: los demás ya lanzaron arriba.
        metricas.counter("tpa.entregas.estado", "estado", estado).increment();
    }

    private Ruta buscarRutaEnCurso(UUID idDonacion) {
        return repoRutas.findFirstByParadasItemsIdDonacionAndEstado(idDonacion, EstadoRuta.EN_CURSO)
                .orElseThrow(() -> new IllegalStateException(
                        "La donación " + idDonacion + " no pertenece a una ruta en curso."));
    }

    private void sincronizarConRutaEnCurso(UUID idDonacion, ItemEntrega item) {
        repoRutas.findFirstByParadasItemsIdDonacionAndEstado(idDonacion, EstadoRuta.EN_CURSO)
                .ifPresent(ruta -> gestorRutas.sincronizarItem(ruta, item));
    }

    public BienesDTO obtenerEntregasNoRecibidas() {
        List<ItemEntrega> items = repoItemEntrega.findByEstado(EstadoEntrega.NO_RECIBIDA);
        return new BienesDTO().aplicar(items);
    }

    public Page<BienDTO> obtenerEntregasNoRecibidasPaginadas(Pageable pageable, String q) {
        List<BienDTO> bienes = repoItemEntrega.findByEstado(EstadoEntrega.NO_RECIBIDA).stream()
                .map(item -> new BienDTO().aplicar(item))
                .filter(bien -> coincide(bien, q))
                .toList();
        int inicio = (int) Math.min(pageable.getOffset(), bienes.size());
        int fin = Math.min(inicio + pageable.getPageSize(), bienes.size());
        return new PageImpl<>(bienes.subList(inicio, fin), pageable, bienes.size());
    }

    private static boolean coincide(BienDTO bien, String q) {
        if (q == null || q.isBlank()) {
            return true;
        }
        String termino = q.trim().toLowerCase();
        StringBuilder texto = new StringBuilder();
        if (bien.getIdDonacion() != null) {
            texto.append(bien.getIdDonacion()).append(' ');
        }
        if (bien.getEstado() != null) {
            texto.append(bien.getEstado()).append(' ');
        }
        if (bien.getEntidadDestino() != null) {
            var d = bien.getEntidadDestino();
            texto.append(d.getCalleUno() != null ? d.getCalleUno() : "").append(' ')
                 .append(d.getAltura() != null ? d.getAltura() : "").append(' ')
                 .append(d.getCiudad() != null ? d.getCiudad() : "");
        }
        return texto.toString().toLowerCase().contains(termino);
    }
}
