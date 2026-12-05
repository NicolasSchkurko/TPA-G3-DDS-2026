package ar.edu.utn.frba.ddsi.incentivos.controllers;

import ar.edu.utn.frba.ddsi.incentivos.clients.N8nClient;
import ar.edu.utn.frba.ddsi.incentivos.services.PublicacionesN8nService;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Callback asíncrono de n8n (P6): el webhook responde un ACK al instante y este
 * endpoint recibe el resultado cuando termina el procesamiento (AI Horde puede
 * tardar minutos). Con el éxito se actualiza la imagen de la insignia y se
 * confirma la fila del outbox; con el fallo se agenda el reintento.
 */
@RestController
@RequestMapping("/api/publicaciones")
public class PublicacionResultadoController {

    private final PublicacionesN8nService publicaciones;
    private final N8nClient n8nClient;

    public PublicacionResultadoController(PublicacionesN8nService publicaciones,
                                          N8nClient n8nClient) {
        this.publicaciones = publicaciones;
        this.n8nClient = n8nClient;
    }

    public record Resultado(Boolean exito, String urlImagen, String error) { }

    @PostMapping("/{id}/resultado")
    public ResponseEntity<Map<String, Object>> resultado(@PathVariable UUID id,
                                                         @RequestBody Resultado resultado) {
        boolean ok = Boolean.TRUE.equals(resultado.exito())
                && resultado.urlImagen() != null
                && !resultado.urlImagen().isBlank();
        if (ok) {
            publicaciones.insigniaDe(id).ifPresent(idInsignia ->
                    n8nClient.actualizarImagenInsignia(idInsignia, resultado.urlImagen()));
            publicaciones.confirmar(id);
            return ResponseEntity.ok(Map.of("ok", true));
        }
        String error = resultado.error() == null || resultado.error().isBlank()
                ? "n8n reportó un fallo sin detalle"
                : resultado.error();
        publicaciones.reintentar(id, LocalDateTime.now(), error);
        return ResponseEntity.accepted().body(Map.of("ok", false));
    }
}
