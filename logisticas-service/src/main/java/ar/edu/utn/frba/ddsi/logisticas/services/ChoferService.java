package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.dto.chofer.ChoferDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.chofer.ChoferesDTO;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorChoferes;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioChoferes;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ChoferService {
  private final RepositorioChoferes repoChoferes;
  private final GestorChoferes gestorChoferes;
  private final RepositorioRutas repoRutas;

  private static final Set<EstadoRuta> RUTA_ACTIVA = EnumSet.of(EstadoRuta.PROGRAMADA, EstadoRuta.EN_CURSO);

  public ChoferService(RepositorioChoferes repoChoferes, GestorChoferes gestorChoferes,
                       RepositorioRutas repoRutas) {
    this.repoChoferes = repoChoferes;
    this.gestorChoferes = gestorChoferes;
    this.repoRutas = repoRutas;
  }

  public Page<ChoferDTO> findAll(Pageable pageable) {
    return repoChoferes.findActivos(pageable).map(chofer -> new ChoferDTO().aplicar(chofer));
  }

  public Page<ChoferDTO> buscar(String q, Boolean disponible, Pageable pageable) {
    String texto = q == null || q.isBlank() ? null : escaparRegex(q.trim());
    Page<Chofer> pagina;
    if (texto != null && disponible != null) {
      pagina = repoChoferes.findActivosByTextoYDisponible(texto, disponible, pageable);
    } else if (texto != null) {
      pagina = repoChoferes.findActivosByTexto(texto, pageable);
    } else if (disponible != null) {
      pagina = repoChoferes.findActivosByDisponible(disponible, pageable);
    } else {
      pagina = repoChoferes.findActivos(pageable);
    }
    return pagina.map(chofer -> new ChoferDTO().aplicar(chofer));
  }

  private static String escaparRegex(String valor) {
    return valor.replaceAll("([\\\\.^$|?*+()\\[\\]{}])", "\\\\$1");
  }

  public ChoferDTO findById(UUID id) {
    Chofer chofer = repoChoferes.findById(id)
            .filter(Chofer::isActivo)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
    return new ChoferDTO().aplicar(chofer);
  }

  public ChoferDTO create(ChoferDTO dto) {
    Chofer nuevoChofer = dto.toDomain();
    repoChoferes.save(nuevoChofer);
    return new ChoferDTO().aplicar(nuevoChofer);
  }

  public ChoferesDTO createMultiple(ChoferesDTO dtos) {
    return new ChoferesDTO(dtos.getChoferes().stream()
            .map(this::create).toList());
  }

  public ChoferDTO update(UUID id, ChoferDTO dto) {
    Optional<Ruta> rutaActiva = rutaActivaDeChofer(id);
    if (rutaActiva.isPresent() && Boolean.TRUE.equals(dto.getDisponible())) {
      throw new IllegalStateException(mensajeNoDisponible(id, rutaActiva.get().getEstado()));
    }
    Boolean disponible = rutaActiva.isPresent() ? Boolean.FALSE : dto.getDisponible();
    Chofer actualizado = gestorChoferes.actualizar(id, dto.getNombre(), dto.getEmail(), disponible);
    return new ChoferDTO().aplicar(actualizado);
  }

  public void delete(UUID id) {
    Optional<Ruta> rutaActiva = rutaActivaDeChofer(id);
    if (rutaActiva.isPresent()) {
      throw new IllegalStateException("No se puede eliminar al chofer: tiene una ruta "
              + etiqueta(rutaActiva.get().getEstado()) + " activa. Finalizala primero.");
    }
    gestorChoferes.darDeBaja(id);
  }

  public String cambiarDisponibilidad(UUID id, Map<String, Boolean> body) {
    if (body == null || !body.containsKey("disponible") || body.get("disponible") == null) {
      throw new IllegalArgumentException("El campo 'disponible' es obligatorio.");
    }

    boolean disponible = body.get("disponible");
    if (disponible) {
      Optional<Ruta> rutaActiva = rutaActivaDeChofer(id);
      if (rutaActiva.isPresent()) {
        throw new IllegalStateException(mensajeNoDisponible(id, rutaActiva.get().getEstado()));
      }
    }
    gestorChoferes.cambiarDisponibilidad(id, disponible);
    return disponible ? "Chofer marcado como disponible." : "Chofer marcado como ocupado.";
  }

  private Optional<Ruta> rutaActivaDeChofer(UUID id) {
    if (id == null || repoRutas == null) {
      return Optional.empty();
    }
    return repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstadoIn(id, RUTA_ACTIVA);
  }

  private static String mensajeNoDisponible(UUID id, EstadoRuta estado) {
    return "No se puede marcar como disponible al chofer: tiene una ruta "
            + etiqueta(estado) + " activa. Finalizá la ruta para liberarlo.";
  }

  private static String etiqueta(EstadoRuta estado) {
    return estado == EstadoRuta.EN_CURSO ? "en curso" : "programada";
  }
}
