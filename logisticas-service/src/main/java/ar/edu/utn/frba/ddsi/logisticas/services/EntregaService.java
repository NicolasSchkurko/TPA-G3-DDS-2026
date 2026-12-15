package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.ActualizacionEntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienesDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorCicloEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorRegistroEntregas;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class EntregaService {

    private final RepositorioItemEntrega repoItemEntrega;
    private final GestorRegistroEntregas gestorRegistroEntregas;
    private final GestorCicloEntrega gestorCicloEntrega;
    private final MeterRegistry metricas;
    private final Counter entregasAsignadas;

    public EntregaService(RepositorioItemEntrega repoItemEntrega,
                          GestorRegistroEntregas gestorRegistroEntregas,
                          GestorCicloEntrega gestorCicloEntrega,
                          MeterRegistry metricas) {
        this.repoItemEntrega = repoItemEntrega;
        this.gestorRegistroEntregas = gestorRegistroEntregas;
        this.gestorCicloEntrega = gestorCicloEntrega;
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
        gestorRegistroEntregas.registrar(request);
        entregasAsignadas.increment();
    }

    public void actualizarEstado(UUID idDonacion, ActualizacionEntregaDTO request) {
        if (request == null || request.getEstado() == null) {
            throw new IllegalArgumentException("El estado no puede ser nulo");
        }

        String estado = request.getEstado().toUpperCase();
        switch (estado) {
            case "EN_CAMINO" -> gestorCicloEntrega.iniciarEntrega(idDonacion);
            case "RECIBIDA" -> gestorCicloEntrega.confirmarRecepcion(idDonacion, request.getFotoUrl());
            case "ENTREGADA" -> gestorCicloEntrega.confirmar(idDonacion, request.getFotoUrl());
            case "NO_RECIBIDA" -> gestorCicloEntrega.marcarFallida(idDonacion, request.getJustificacion());
            case "PENDIENTE" -> gestorCicloEntrega.reingresar(idDonacion);
            default -> throw new IllegalArgumentException(
                    "Estado no válido. Use EN_CAMINO, RECIBIDA, ENTREGADA, NO_RECIBIDA o PENDIENTE.");
        }
        // El tag queda acotado a los estados válidos: los demás ya lanzaron arriba.
        metricas.counter("tpa.entregas.estado", "estado", estado).increment();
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
