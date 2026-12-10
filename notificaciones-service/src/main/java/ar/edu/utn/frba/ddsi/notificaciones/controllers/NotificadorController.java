package ar.edu.utn.frba.ddsi.notificaciones.controllers;

import ar.edu.utn.frba.ddsi.notificaciones.controllers.request.NotificacionFiltroRequest;
import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.AnonimizarDireccionesRequest;
import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.LecturasNotificacionRequest;
import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.SolicitudAceptadaDTO;
import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.SolicitudNotificacionDTO;
import ar.edu.utn.frba.ddsi.notificaciones.mappers.NotificacionMapper;
import ar.edu.utn.frba.ddsi.notificaciones.models.entities.mediodeenvio.MedioDeEnvioFactory;
import ar.edu.utn.frba.ddsi.notificaciones.models.entities.notificacion.Notificacion;
import ar.edu.utn.frba.ddsi.notificaciones.services.LecturasNotificacionesService;
import ar.edu.utn.frba.ddsi.notificaciones.services.NotificadorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/notificaciones")
@Tag(name = "Servicio de Notificaciones", description = "Endpoints para la recepción, encolamiento y despacho de alertas del sistema (Mails, Mensajería, etc.).")
public class NotificadorController {

    private static final Logger log = LoggerFactory.getLogger(NotificadorController.class);

    private final NotificadorService notificadorService;
    private final NotificacionMapper notificacionMapper;
    private final MedioDeEnvioFactory medioDeEnvioFactory;
    private final LecturasNotificacionesService lecturasNotificacionesService;

    public NotificadorController(NotificadorService notificadorService,
                                 NotificacionMapper notificacionMapper,
                                 MedioDeEnvioFactory medioDeEnvioFactory,
                                 LecturasNotificacionesService lecturasNotificacionesService) {
        this.notificadorService = notificadorService;
        this.notificacionMapper = notificacionMapper;
        this.medioDeEnvioFactory = medioDeEnvioFactory;
        this.lecturasNotificacionesService = lecturasNotificacionesService;
    }

    @Operation(
            summary = "Recibir y procesar solicitud de notificación",
            description = "Punto de entrada asincrónico para que otros microservicios soliciten el envío de un mensaje. " +
                    "El sistema valida la estructura y acepta la petición para ser procesada en segundo plano por el motor de notificaciones."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "202", description = "Solicitud aceptada y encolada; devuelve el id y la cabecera Location del recurso"),
            @ApiResponse(responseCode = "400", description = "Error de validación en los datos de la solicitud (cuerpo malformado, faltan campos obligatorios o medio de contacto desconocido)")
    })
    @PostMapping
    public ResponseEntity<SolicitudAceptadaDTO> recibirSolicitudNotificacion(
            @Valid @RequestBody SolicitudNotificacionDTO dto) {
        log.info("[HTTP] POST /api/notificaciones | medio='{}', destino='{}', asunto='{}'",
                dto.getMedioDeContacto(), dto.getDireccionDeContacto(), dto.getAsuntoMensaje());

        // Validación en el borde: un medio fuera del contrato se rechaza con 400 antes de persistir.
        // La excepción la traduce GlobalExceptionHandler a 400 Bad Request.
        medioDeEnvioFactory.mapearAMedioEnvio(dto.getMedioDeContacto());

        UUID id = notificadorService.procesarSolicitudDeNotificacion(dto);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .replaceQuery(null)
                .path("/{id}")
                .buildAndExpand(id)
                .toUri();

        log.info("[HTTP] Solicitud aceptada (202) para '{}' con id {}", dto.getDireccionDeContacto(), id);
        return ResponseEntity.accepted()
                .location(location)
                .body(new SolicitudAceptadaDTO(id.toString()));
    }

    @Operation(summary = "Reintentar el envío de una notificación")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "202", description = "Reintento encolado; se vuelve a publicar el aviso"),
            @ApiResponse(responseCode = "404", description = "La notificación no existe"),
            @ApiResponse(responseCode = "409", description = "La notificación ya fue enviada o está en curso")
    })
    @PostMapping("/{id}/reintento")
    public ResponseEntity<SolicitudAceptadaDTO> reintentarNotificacion(@PathVariable UUID id) {
        notificadorService.reintentar(id);

        log.info("[HTTP] Reintento aceptado (202) para la notificación {}", id);
        return ResponseEntity.accepted().body(new SolicitudAceptadaDTO(id.toString()));
    }

    @Operation(summary = "Listar notificaciones paginadas, con filtro opcional por estado")
    @GetMapping
    public ResponseEntity<Page<NotificacionDTO>> listarNotificaciones(
            @ParameterObject @ModelAttribute NotificacionFiltroRequest filtros,
            @PageableDefault(page = 0, size = 10, sort = "fechaCreacion",
                    direction = Sort.Direction.DESC) Pageable pageable) {
        String destinatario = filtros.destinatario();
        return ResponseEntity.ok(destinatario == null || destinatario.isBlank()
                ? notificadorService.listar(filtros.estado(), pageable)
                : notificadorService.listarPorDestinatario(destinatario, filtros.estado(), pageable));
    }

    @Operation(summary = "Ver notificacion por id")
    @GetMapping("/{id}")
    public ResponseEntity<NotificacionDTO> obtenerNotificacion(@PathVariable UUID id) {
        Optional<Notificacion> notificacion = notificadorService.obtenerPorId(id);
        return notificacion
                .map(d -> ResponseEntity.ok(notificacionMapper.notificacionDTO(d)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Operation(summary = "Listar los IDs de notificaciones leídas por un usuario")
    @GetMapping("/lecturas")
    public List<UUID> listarLeidas(@RequestParam String usuarioId) {
        return lecturasNotificacionesService.listarLeidas(usuarioId);
    }

    @Operation(summary = "Marcar notificaciones como leídas para un usuario")
    @PostMapping("/lecturas")
    public ResponseEntity<Void> marcarLeidas(@Valid @RequestBody LecturasNotificacionRequest request) {
        lecturasNotificacionesService.marcarLeidas(request.usuarioId(), request.notificacionIds());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Anonimizar la dirección de contacto de un usuario dado de baja")
    @PostMapping("/anonimizar")
    public ResponseEntity<java.util.Map<String, Integer>> anonimizarDirecciones(
            @Valid @RequestBody AnonimizarDireccionesRequest request) {
        int actualizadas = notificadorService.anonimizarDirecciones(request.direcciones());
        return ResponseEntity.ok(java.util.Map.of("actualizadas", actualizadas));
    }

}
