package ar.edu.utn.frba.ddsi.donaciones.controllers;

import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.MediosContactoDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.personadonante.PersonaDonanteDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.personadonante.ReporteImportacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.lector.csv.MapeoCSV;
import ar.edu.utn.frba.ddsi.donaciones.services.DonanteService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.UUID;

@RestController
@RequestMapping("/api/personas") //legacy, deberiamos cambiarlo a donantes
public class DonanteController {

  private final DonanteService donanteService;

  public DonanteController(DonanteService donanteService) {
    this.donanteService = donanteService;
  }

  @Operation(summary = "Crear/registrar nuevo donante")
  @PostMapping
  public ResponseEntity<?> registrarDonante(@RequestBody PersonaDonanteDTO dto) {
    try {
      PersonaDonanteDTO personaCreada = donanteService.crearPersona(dto);
      return new ResponseEntity<>(personaCreada, HttpStatus.CREATED);
    } catch (IllegalArgumentException e) {
      return ResponseEntity.badRequest().body(e.getMessage());
    }
  }

  @Operation(summary = "Obtener todos los donantes")
  @GetMapping
  public ResponseEntity<Page<PersonaDonanteDTO>> obtenerTodas(
      @PageableDefault(page = 0, size = 10) Pageable pageable,
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "tipo", required = false) String tipo
  ) {
    if ((q == null || q.isBlank()) && (tipo == null || tipo.isBlank())) {
      return ResponseEntity.ok(donanteService.listarTodas(pageable));
    }
    return ResponseEntity.ok(donanteService.buscarAdmin(pageable, q, tipo));
  }

  @Operation(summary = "Obtener donante por id")
  @GetMapping("/{id}")
  public ResponseEntity<PersonaDonanteDTO> obtenerDonantePorId(@PathVariable UUID id) {
    return ResponseEntity.ok(donanteService.buscarPorId(id));
  }

  @Operation(summary = "Obtener donante por nombre")
  @GetMapping("/buscar")
  public ResponseEntity<PersonaDonanteDTO> buscarDonantePorNombre(@RequestParam String nombre) {
    PersonaDonanteDTO resultado = donanteService.buscarPorNombre(nombre);
    if (resultado == null) {
      return ResponseEntity.notFound().build();
    }
    return ResponseEntity.ok(resultado);
  }

  @Operation(summary = "Actualizar donante por id")
  @PutMapping("/{id}")
  public ResponseEntity<PersonaDonanteDTO> actualizarDonante(@PathVariable UUID id, @RequestBody PersonaDonanteDTO dto) {
    PersonaDonanteDTO actualizada = donanteService.actualizarPersona(id, dto);
    return ResponseEntity.ok(actualizada);
  }

  @Operation(summary = "Eliminar donante por id")
  @DeleteMapping("/{id}")
  public ResponseEntity<Void> eliminarDonante(@PathVariable UUID id) {
    donanteService.eliminarPersona(id);
    return ResponseEntity.noContent().build();
  }

  @Operation(summary = "Importar donantes desde CSV")
  @PostMapping("/importar")
  public ResponseEntity<?> importarDonanteCSV(
      @RequestPart("file") MultipartFile file,
      @RequestParam("mapeos") String mapeosDtoJson) {
    try {
      if (file.isEmpty()) {
        return ResponseEntity.badRequest().body("El archivo enviado está vacío.");
      }
      ObjectMapper objectMapper = new ObjectMapper();
      List<MapeoCSV> mapeosDominio = objectMapper.readValue(
          mapeosDtoJson,
          new TypeReference<List<MapeoCSV>>() {}
      );
      UUID importId = donanteService.importarDonantes(file, mapeosDominio);
      // El id se consulta en GET /personas/importar/{importId} para ver cuántos entraron,
      // cuántos fallaron y por qué: antes el 202 no decía nada más.
      return ResponseEntity.status(HttpStatus.ACCEPTED).body(importId);
    } catch (RejectedExecutionException saturada) {
      return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
          .body("Hay importaciones en curso y la cola está llena; reintentá en unos minutos.");
    } catch (RuntimeException | JsonProcessingException e) {
      return ResponseEntity.badRequest().body(e.getMessage());
    }
  }

  @Operation(summary = "Ver el estado/reporte de una importación de donantes por CSV")
  @GetMapping("/importar/{importId}")
  public ResponseEntity<ReporteImportacionDTO> obtenerReporteImportacion(@PathVariable UUID importId) {
    return ResponseEntity.ok(donanteService.obtenerReporteImportacion(importId));
  }

  // ENDPOINTS DE MEDIOS DE CONTACTO
  @Operation(summary = "Obtener medios de contacto de donante")
  @GetMapping("/{id}/medios-contacto")
  public ResponseEntity<List<MediosContactoDTO>> obtenerMediosContacto(@PathVariable UUID id) {
    try {
      return ResponseEntity.ok(donanteService.obtenerMediosContacto(id));
    } catch (IllegalArgumentException e) {
      return ResponseEntity.notFound().build();
    }
  }

  @Operation(summary = "Agregar medio de contacto a donante")
  @PostMapping("/{id}/medios-contacto")
  public ResponseEntity<?> agregarMedioContacto(@PathVariable UUID id, @Valid @RequestBody MediosContactoDTO dto) {
    try {
      PersonaDonanteDTO actualizada = donanteService.agregarMedioContacto(id, dto);
      return new ResponseEntity<>(actualizada, HttpStatus.CREATED);
    } catch (IllegalArgumentException e) {
      return ResponseEntity.badRequest().body(e.getMessage());
    }
  }

  @Operation(summary = "Eliminar medio de contacto a donante")
  @DeleteMapping("/{id}/medios-contacto")
  public ResponseEntity<?> eliminarMedioContacto(@PathVariable UUID id, @RequestBody MediosContactoDTO dto) {
    try {
      PersonaDonanteDTO actualizada = donanteService.eliminarMedioContacto(id, dto);
      return ResponseEntity.ok(actualizada);
    } catch (IllegalArgumentException e) {
      return ResponseEntity.badRequest().body(e.getMessage());
    }
  }
}
