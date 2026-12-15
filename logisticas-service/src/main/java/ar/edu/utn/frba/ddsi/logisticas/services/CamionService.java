package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.dto.camion.CamionDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.camion.CamionesDTO;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioChoferes;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class CamionService {
  private final GestorCamiones gestorCamiones;
  private final RepositorioCamiones repoCamiones;
  private final RepositorioChoferes repoChoferes;
  private final RepositorioRutas repoRutas;

  /** Estados en los que la ruta todavía está en juego: ahí no se puede cambiar quién maneja. */
  private static final Set<EstadoRuta> RUTA_ACTIVA = EnumSet.of(EstadoRuta.PROGRAMADA, EstadoRuta.EN_CURSO);

  public CamionService(GestorCamiones gestorCamiones, RepositorioCamiones repoCamiones,
                       RepositorioChoferes repoChoferes, RepositorioRutas repoRutas) {
    this.gestorCamiones = gestorCamiones;
    this.repoCamiones = repoCamiones;
    this.repoChoferes = repoChoferes;
    this.repoRutas = repoRutas;
  }

  // MÉTODOS CRUD
  public Page<CamionDTO> findAll(Pageable pageable) {
    return repoCamiones.findAll(pageable).map(camion -> new CamionDTO().aplicar(camion));
  }

  public Page<CamionDTO> buscar(String q, Boolean disponible, Pageable pageable) {
    String texto = q == null || q.isBlank() ? null : q.trim();
    Page<Camion> pagina;
    if (texto != null && disponible != null) {
      pagina = repoCamiones.findByPatenteContainingIgnoreCaseAndDisponible(texto, disponible, pageable);
    } else if (texto != null) {
      pagina = repoCamiones.findByPatenteContainingIgnoreCase(texto, pageable);
    } else if (disponible != null) {
      pagina = repoCamiones.findByDisponible(disponible, pageable);
    } else {
      pagina = repoCamiones.findAll(pageable);
    }
    return pagina.map(camion -> new CamionDTO().aplicar(camion));
  }

  public CamionDTO findById(String patente) {
    Camion camion = repoCamiones.findById(patente)
            .orElseThrow(() -> new RecursoNoEncontradoException("Camión no encontrado"));
    return new CamionDTO().aplicar(camion);
  }

  public CamionDTO create(CamionDTO dto) {
    Camion nuevoCamion = dto.toDomain();
    if (dto.getIdChofer() != null) {
      Chofer chofer = repoChoferes.findById(dto.getIdChofer())
              .filter(Chofer::isActivo)
              .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
      nuevoCamion.setChofer(chofer);
    }
    repoCamiones.save(nuevoCamion);
    return new CamionDTO().aplicar(nuevoCamion);
  }

  public CamionesDTO createMultiple(CamionesDTO dtos) {
    return new CamionesDTO(dtos.getCamiones().stream()
            .map(this::create).toList());
  }

  public CamionDTO update(String patente, CamionDTO dto) {
    Chofer nuevoChofer = dto.getIdChofer() != null ? repoChoferes.findById(dto.getIdChofer())
            .filter(Chofer::isActivo)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado")) : null;
    Camion camionExistente = repoCamiones.findById(patente)
            .orElseThrow(() -> new RecursoNoEncontradoException("Camión no encontrado"));

    Optional<Ruta> rutaActiva = rutaActivaDeCamion(patente);
    if (rutaActiva.isPresent() && Boolean.TRUE.equals(dto.getDisponible())) {
      throw new IllegalStateException(mensajeNoDisponible(patente, rutaActiva.get().getEstado()));
    }

    validarCambioDeChofer(camionExistente, nuevoChofer);

    Boolean disponible = rutaActiva.isPresent() ? Boolean.FALSE : dto.getDisponible();
    Camion camionActualizado = gestorCamiones.actualizarCamion(camionExistente, nuevoChofer,
            dto.getCapacidadVolumen(), dto.getAltura(), dto.getCapacidadCarga(), disponible);
    repoCamiones.save(camionActualizado);
    return new CamionDTO().aplicar(camionActualizado);
  }

  private Optional<Ruta> rutaActivaDeCamion(String patente) {
    if (patente == null || patente.isBlank() || repoRutas == null) {
      return Optional.empty();
    }
    return repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(patente, RUTA_ACTIVA);
  }

  private static String mensajeNoDisponible(String patente, EstadoRuta estado) {
    return "No se puede marcar como disponible el camión " + patente
            + ": tiene una ruta " + etiqueta(estado)
            + " activa. Finalizá la ruta para liberarlo.";
  }

  /** El chofer de un camión con una ruta programada o en curso no se puede cambiar: la ruta ya se le asignó a
   * esa persona. Tampoco se puede asignar un chofer que ya maneja otra ruta activa. */
  private void validarCambioDeChofer(Camion camion, Chofer nuevoChofer) {
    if (nuevoChofer == null || repoRutas == null) {
      return;
    }
    UUID actual = camion.getChofer() != null ? camion.getChofer().getIdChofer() : null;
    if (Objects.equals(actual, nuevoChofer.getIdChofer())) {
      return;
    }
    Optional<Ruta> rutaDelCamion = repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(camion.getPatente(), RUTA_ACTIVA);
    if (rutaDelCamion.isPresent()) {
      throw new IllegalStateException("No se puede cambiar el chofer del camión " + camion.getPatente()
              + ": tiene una ruta " + etiqueta(rutaDelCamion.get().getEstado())
              + ". Esperá a que la ruta termine para reasignarlo.");
    }
    Optional<Ruta> rutaDelChofer = repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstadoIn(
            nuevoChofer.getIdChofer(), RUTA_ACTIVA);
    if (rutaDelChofer.isPresent()) {
      throw new IllegalStateException("No se puede asignar a " + nuevoChofer.getNombre()
              + ": ya tiene una ruta " + etiqueta(rutaDelChofer.get().getEstado()) + " con otro camión.");
    }
  }

  private static String etiqueta(EstadoRuta estado) {
    return estado == EstadoRuta.EN_CURSO ? "en curso" : "programada";
  }

  public void delete(String patente) {
    repoCamiones.findById(patente)
            .orElseThrow(() -> new RecursoNoEncontradoException("Camión no encontrado"));
    Optional<Ruta> rutaActiva = rutaActivaDeCamion(patente);
    if (rutaActiva.isPresent()) {
      throw new IllegalStateException("No se puede eliminar el camión " + patente
              + ": tiene una ruta " + etiqueta(rutaActiva.get().getEstado())
              + " activa. Finalizá la ruta primero.");
    }
    repoCamiones.deleteById(patente);
  }

  public String cambiarDisponibilidad(String patente, Map<String, Boolean> body) {
    if (body == null || !body.containsKey("disponible") || body.get("disponible") == null) {
      throw new IllegalArgumentException("El campo 'disponible' es obligatorio.");
    }

    boolean disponible = body.get("disponible");
    Camion camion = repoCamiones.findById(patente)
            .orElseThrow(() -> new RecursoNoEncontradoException("Camión no encontrado"));
    if (disponible) {
      Optional<Ruta> rutaActiva = rutaActivaDeCamion(patente);
      if (rutaActiva.isPresent()) {
        throw new IllegalStateException(mensajeNoDisponible(patente, rutaActiva.get().getEstado()));
      }
    }
    gestorCamiones.cambiarDisponibilidad(camion, disponible);
    repoCamiones.save(camion);
    return disponible ? "Camión marcado como disponible." : "Camión marcado como ocupado.";
  }

}
