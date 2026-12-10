package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.dto.SeguimientoDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.services.EntidadContext;
import ar.edu.utn.frba.ddsi.front.services.FrontLiveUpdates;
import ar.edu.utn.frba.ddsi.front.services.NotificacionesDerivadasService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Endpoints BFF para AJAX/polling del portal de entidad. Reutilizan el mismo caché por request que las
 * páginas, así el header y los widgets no duplican llamadas al backend. */
@RestController
@RequestMapping("/api/entidad")
public class EntidadApiController {

    private final EntidadContext entidadContext;
    private final FrontLiveUpdates liveUpdates;

    @Autowired
    public EntidadApiController(EntidadContext entidadContext, FrontLiveUpdates liveUpdates) {
        this.entidadContext = entidadContext;
        this.liveUpdates = liveUpdates;
    }

    /** Constructor conservado para pruebas unitarias que solo ejercitan los endpoints REST. */
    public EntidadApiController(EntidadContext entidadContext) {
        this(entidadContext, null);
    }

    /** Estado completo de seguimiento para el polling del mapa. */
    @GetMapping("/seguimiento")
    public SeguimientoDTO seguimiento(Authentication authentication, HttpServletRequest request) {
        var entidad = entidadContext.entidad(request, authentication);
        if (entidad == null) {
            SeguimientoDTO vacio = new SeguimientoDTO();
            vacio.setGeneradoEn(OffsetDateTime.now().toString());
            return vacio;
        }
        return entidadContext.seguimiento(request, authentication);
    }

    /** Donaciones actuales de la entidad para refrescar etiquetas de estado del dashboard. */
    @GetMapping("/donaciones")
    public List<DonacionDTO> donaciones(Authentication authentication, HttpServletRequest request) {
        if (entidadContext.entidad(request, authentication) == null) {
            return List.of();
        }
        return entidadContext.donaciones(request, authentication);
    }

    /** Flujo SSE autenticado. Solo transmite invalidaciones; el navegador vuelve a leer
     * los datos por los endpoints REST protegidos de esta entidad. */
    @GetMapping(path = "/seguimiento/eventos", produces = "text/event-stream")
    public SseEmitter eventosSeguimiento() {
        return liveUpdates.subscribe();
    }

    /** Contador de avisos sin leer para el badge del header. */
    @GetMapping("/notificaciones/count")
    public Map<String, Object> count(Authentication authentication, HttpServletRequest request, HttpSession session) {
        List<NotificacionesDerivadasService.Notificacion> notificaciones =
                entidadContext.notificaciones(request, authentication, session);
        long sinLeer = NotificacionesDerivadasService.sinLeer(notificaciones);
        return Map.of("sinLeer", sinLeer);
    }

    /** Marca una notificación como leída: persiste las del sistema y guarda en sesión la actividad. */
    @PostMapping("/notificaciones/{id}/leida")
    public ResponseEntity<Map<String, Object>> marcarLeida(@PathVariable String id,
                                                            Authentication authentication,
                                                            HttpSession session) {
        entidadContext.marcarLeida(authentication, session, id);
        return ResponseEntity.ok(Map.of("ok", true));
    }
}
