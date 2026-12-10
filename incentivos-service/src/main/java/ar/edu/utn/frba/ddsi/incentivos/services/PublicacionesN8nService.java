package ar.edu.utn.frba.ddsi.incentivos.services;

import ar.edu.utn.frba.ddsi.incentivos.dto.n8n.PerfilPublicacionDTO;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.PublicacionPendienteN8n;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioPublicacionesPendientes;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Operaciones transaccionales para encolar y reclamar publicaciones de n8n. */
@Slf4j
@Service
public class PublicacionesN8nService {

    private static final long LEASE_SEGUNDOS = 300;
    /** Ventana para el callback asíncrono de n8n (AI Horde puede tardar minutos). */
    private static final long LEASE_CALLBACK_SEGUNDOS = 7200;
    private static final long RETRASO_BASE_SEGUNDOS = 30;
    private static final long RETRASO_MAXIMO_SEGUNDOS = 3600;
    private static final int MAX_INTENTOS = 10;

    private final RepositorioPublicacionesPendientes repositorio;
    private final Map<String, Counter> publicaciones;

    public PublicacionesN8nService(RepositorioPublicacionesPendientes repositorio,
                                   MeterRegistry meterRegistry) {
        this.repositorio = repositorio;
        this.publicaciones = new HashMap<>();
        for (String resultado : List.of("encolada", "confirmada", "reintentada", "descartada")) {
            publicaciones.put(resultado, Counter.builder("tpa.publicaciones")
                    .description("Publicaciones a n8n por resultado")
                    .tag("resultado", resultado)
                    .register(meterRegistry));
        }
    }

    /**
     * Persiste el evento en la transaccion activa que tambien guarda el perfil.
     *
     * @param publicacion contenido a publicar
     */
    @Transactional
    public void encolar(PerfilPublicacionDTO publicacion) {
        repositorio.save(new PublicacionPendienteN8n(publicacion, LocalDateTime.now()));
        publicaciones.get("encolada").increment();
    }

    /**
     * Reclama una publicacion disponible y confirma el lease antes de llamar a n8n.
     *
     * @param ahora instante usado para buscar y fijar el lease
     * @return publicacion reclamada, si hay una disponible
     */
    @Transactional
    public Optional<PublicacionReclamada> reclamarSiguiente(LocalDateTime ahora) {
        return repositorio.buscarSiguienteParaEnviar(ahora, PageRequest.of(0, 1)).stream()
                .findFirst()
                .map(publicacion -> {
                    publicacion.reclamarHasta(ahora.plusSeconds(LEASE_SEGUNDOS));
                    return new PublicacionReclamada(publicacion.getId(), publicacion.comoDto(),
                            publicacion.getIntentos());
                });
    }

    /**
     * Extiende el lease de una publicación ya entregada a n8n que espera el callback
     * asíncrono con la imagen. Sin esto, el scheduler la reenviaría al vencer el lease.
     */
    @Transactional
    public void esperarCallback(UUID id) {
        repositorio.findById(id).ifPresent(publicacion ->
                publicacion.reclamarHasta(
                        LocalDateTime.now().plusSeconds(LEASE_CALLBACK_SEGUNDOS)));
    }

    /** Id de insignia asociado a la fila (vacío si no tiene o ya fue confirmada). */
    public java.util.Optional<UUID> insigniaDe(UUID id) {
        return repositorio.findById(id)
                .map(PublicacionPendienteN8n::getIdInsignia);
    }

    /**
     * Elimina una publicacion que n8n confirmo.
     *
     * @param id identificador de la fila enviada
     */
    @Transactional
    public void confirmar(UUID id) {
        repositorio.deleteById(id);
        publicaciones.get("confirmada").increment();
    }

    /**
     * Libera el lease y agenda el siguiente intento con espera exponencial acotada.
     *
     * @param id identificador de la fila fallida
     * @param ahora instante de referencia
     * @param error detalle retornado por el cliente HTTP
     */
    @Transactional
    public void reintentar(UUID id, LocalDateTime ahora, String error) {
        PublicacionPendienteN8n publicacion = repositorio.findById(id)
                .orElseThrow(() -> new IllegalStateException(
                        "No existe la publicacion pendiente " + id));
        if (publicacion.getIntentos() >= MAX_INTENTOS) {
            publicacion.descartar(error);
            publicaciones.get("descartada").increment();
            log.error("Publicacion {} descartada tras {} intentos: {}",
                    id, publicacion.getIntentos(), error);
            return;
        }
        int exponente = Math.min(publicacion.getIntentos() - 1, 7);
        long espera = Math.min(RETRASO_BASE_SEGUNDOS * (1L << exponente),
                RETRASO_MAXIMO_SEGUNDOS);
        publicacion.reintentarEn(ahora.plusSeconds(espera), error);
        publicaciones.get("reintentada").increment();
    }

    /** Una fila reclamada y lista para enviar fuera de la transaccion de base de datos. */
    public record PublicacionReclamada(UUID id,
                                       PerfilPublicacionDTO contenido,
                                       int intentos) {
    }
}
