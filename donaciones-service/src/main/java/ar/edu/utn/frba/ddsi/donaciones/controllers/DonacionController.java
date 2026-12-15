package ar.edu.utn.frba.ddsi.donaciones.controllers;

import ar.edu.utn.frba.ddsi.donaciones.dto.matchmaking.AsignarPropuestaRequestDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.matchmaking.ResultadoMatchmakingDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.donaciones.CambioEstadoDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.donaciones.DonacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.personadonante.FormularioRequestDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.personadonante.FormularioResumenDTO;
import ar.edu.utn.frba.ddsi.donaciones.services.DonacionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/donaciones")
@Tag(name = "Servicio de donaciones", description = "Endpoints para operaciones CRUD de Donaciones")
public class DonacionController {

  private final DonacionService donacionService;

  public DonacionController(DonacionService donacionService) {
    this.donacionService = donacionService;
  }

  @Operation(summary = "Crear una Donación")
  @PostMapping("/formulario")
  public ResponseEntity<List<DonacionDTO>> crearDonacion(@Valid @RequestBody FormularioRequestDTO request) {
    // procesarFormulario ya no devuelve null: tira IllegalArgumentException (-> 400 vía
    // GlobalExceptionHandler) si no encuentra al donante.
    return ResponseEntity.ok(donacionService.procesarFormulario(request));
  }

  @Operation(summary = "Ver formularios registrados (para poder liberar un Donante antes de borrarlo)")
  @GetMapping("/formularios")
  public ResponseEntity<Page<FormularioResumenDTO>> obtenerFormularios(
      @PageableDefault(page = 0, size = 10) Pageable pageable
  ) {
    return ResponseEntity.ok(donacionService.obtenerFormularios(pageable));
  }

  @Operation(summary = "Eliminar un formulario. Formulario.donante_id es FK no nula sin cascade REMOVE: hay que borrar los formularios de un Donante antes de poder borrar al Donante (si no, 409).")
  @DeleteMapping("/formularios/{id}")
  public ResponseEntity<Void> eliminarFormulario(@PathVariable UUID id) {
    donacionService.eliminarFormulario(id);
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "Donaciones de un donante")
  @GetMapping("/donante/{id}")
  public ResponseEntity<List<DonacionDTO>> obtenerDonacionesDeDonante(@PathVariable UUID id) {
    return ResponseEntity.ok(donacionService.obtenerDeDonante(id));
  }

  @Operation(summary = "Ver donaciones")
  @GetMapping
  public ResponseEntity<Page<DonacionDTO>> obtenerDonaciones(
      @PageableDefault(page = 0, size = 10) Pageable pageable,
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "estado", required = false) String estado,
      @RequestParam(name = "priorizarPendientes", defaultValue = "false") boolean priorizarPendientes
  ) {
    if (q == null && estado == null && !priorizarPendientes) {
      return ResponseEntity.ok(donacionService.obtenerTodas(pageable));
    }
    return ResponseEntity.ok(donacionService.buscarAdmin(pageable, q, estado, priorizarPendientes));
  }

  @Operation(summary = "Ver donación por id")
  @GetMapping("/{id}")
  public ResponseEntity<DonacionDTO> obtenerDonacion(@PathVariable UUID id) {
    // Sin catch: GlobalExceptionHandler mapea EntityNotFoundException -> 404 por tipo,
    // en vez de que cualquier RuntimeException (NPE incluido) se lea como "no existe".
    return ResponseEntity.ok(donacionService.obtenerPorId(id));
  }

  @Operation(summary = "Actualizar donación")
  @PutMapping("/{id}")
  public ResponseEntity<DonacionDTO> actualizarDonacion(@PathVariable UUID id, @Valid @RequestBody DonacionDTO dto) {
    return ResponseEntity.ok(donacionService.actualizarDonacion(id, dto));
  }

  @Operation(summary = "Eliminar donación")
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> eliminarDonacion(@PathVariable UUID id) {
    donacionService.eliminarDonacion(id);
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "Cambiar estado de una donación")
  @PatchMapping("/{id}/estado")
  public ResponseEntity<DonacionDTO> cambiarEstado(@PathVariable UUID id, @RequestBody CambioEstadoDTO cambioEstadoDTO) {
    return ResponseEntity.ok(donacionService.cambiarEstado(
        id,
        cambioEstadoDTO.getNuevoEstado(),
        cambioEstadoDTO.getJustificacion()
    ));
  }

  @Operation(summary = "Marcar donación como vencida (Solo Admins)")
  @PatchMapping("/{id}/vencer")
  public ResponseEntity<DonacionDTO> marcarComoVencida(@PathVariable UUID id) {
    return ResponseEntity.ok(donacionService.marcarComoVencida(id));
  }

  @Operation(summary = "Ver resultados de matchmaking pendientes")
  @GetMapping("/pendientes")
  public ResponseEntity<Page<ResultadoMatchmakingDTO>> verResultadosDeMatchmaking(
      @PageableDefault(page = 0, size = 10) Pageable pageable,
      @RequestParam(name = "q", required = false) String q
  ) {
    if (q == null || q.isBlank()) {
      return ResponseEntity.ok(donacionService.obtenerTodosLosResultadosMatchmaking(pageable));
    }
    return ResponseEntity.ok(donacionService.obtenerTodosLosResultadosMatchmaking(pageable, q));
  }

  @Operation(summary = "Ejecutar algoritmos de asignación a demanda")
  @PostMapping("/matchmaking/ejecutar")
  public ResponseEntity<Void> ejecutarMatchmaking() {
    donacionService.ejecutarMatchmakingADemanda();
    return ResponseEntity.ok().build();
  }

  @Operation(summary = "Aprobar asignación de donación")
  @PostMapping("/asignar")
  public ResponseEntity<Void> asignarPropuesta(@Valid @RequestBody AsignarPropuestaRequestDTO request) {
    // Los errores de validacion y de estado los traduce GlobalExceptionHandler
    // a un ErrorResponseDTO uniforme (400/409), no a un body vacio.
    donacionService.asignarPropuesta(
        request.getDonacionId(),
        request.getPosicionPropuesta()
    );
    return ResponseEntity.ok().build();
  }
}
