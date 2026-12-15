package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.dto.rutas.DepositoDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.rutas.RutaDTO;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.parada.Parada;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorPublicacionEventos;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorRutas;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioChoferes;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import ar.edu.utn.frba.ddsi.logisticas.services.configuracion.ConfiguracionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class RutaService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RutaService.class);
  private final RepositorioRutas repoRutas;
  private final RepositorioChoferes repoChoferes;
  private final GestorCamiones gestorCamiones;
  private final RepositorioCamiones repoCamiones;
  private final GestorPublicacionEventos gestorPublicacionEventos;
  private final GestorRutas gestorRutas;
  private final ConfiguracionService configuracion;

  @Value("${logistica.deposito.latitud:-34.5986317}")
  private double depositoLatitud = -34.5986317;

  @Value("${logistica.deposito.longitud:-58.4226973}")
  private double depositoLongitud = -58.4226973;

  @Value("${logistica.deposito.etiqueta:Depósito}")
  private String depositoEtiqueta = "Depósito";

  public RutaService(RepositorioRutas repoRutas,
                     RepositorioChoferes repoChoferes,
                     GestorCamiones gestorCamiones,
                     RepositorioCamiones repoCamiones,
                     GestorPublicacionEventos gestorPublicacionEventos,
                     GestorRutas gestorRutas,
                     ConfiguracionService configuracion) {
    this.repoRutas = repoRutas;
    this.repoChoferes = repoChoferes;
    this.gestorCamiones = gestorCamiones;
    this.repoCamiones = repoCamiones;
    this.gestorPublicacionEventos = gestorPublicacionEventos;
    this.gestorRutas = gestorRutas;
    this.configuracion = configuracion;
  }

  public Page<RutaDTO> findAll(Pageable pageable) {
      return repoRutas.findAll(pageable).map(this::toDto);
  }

  public Page<RutaDTO> buscar(String q, String estado, Pageable pageable) {
      String texto = q == null || q.isBlank() ? null : escaparRegex(q.trim());
      EstadoRuta estadoRuta = null;
      if (estado != null && !estado.isBlank()) {
          try {
              estadoRuta = EstadoRuta.valueOf(estado.trim().toUpperCase());
          } catch (IllegalArgumentException e) {
              throw new IllegalArgumentException("Estado de ruta inválido: " + estado);
          }
      }
      Page<Ruta> pagina;
      if (estadoRuta != null && texto != null) {
          pagina = repoRutas.buscarPorEstadoYPatente(estadoRuta, texto, pageable);
      } else if (estadoRuta != null) {
          pagina = repoRutas.buscarPorEstado(estadoRuta, pageable);
      } else if (texto != null) {
          pagina = repoRutas.buscarPorPatente(texto, pageable);
      } else {
          pagina = repoRutas.findAll(pageable);
      }
      return pagina.map(this::toDto);
  }

  private static String escaparRegex(String valor) {
      return valor.replaceAll("([\\\\.^$|?*+()\\[\\]{}])", "\\\\$1");
  }

  public RutaDTO findById(UUID idRuta) {
    Ruta ruta = repoRutas.findById(idRuta)
            .orElseThrow(() -> new RecursoNoEncontradoException("Ruta no encontrado"));
    return toDto(ruta);
  }

  /** Rutas activas (programadas o en curso) para mapas y seguimiento. */
  public List<RutaDTO> findActivas() {
    return repoRutas.findByEstadoIn(List.of(EstadoRuta.PROGRAMADA, EstadoRuta.EN_CURSO)).stream()
            .map(this::toDto)
            .toList();
  }

  /** Historial paginado de las rutas asignadas a un chofer. */
  public Page<RutaDTO> findByChofer(UUID idChofer, Pageable pageable) {
    repoChoferes.findById(idChofer)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
    return repoRutas.findByCamionAsignadoChoferIdChofer(idChofer, pageable)
            .map(this::toDto);
  }

  /** Ruta que el chofer tiene en curso o programada, si existe. */
  public Optional<RutaDTO> findActiva(UUID idChofer) {
    repoChoferes.findById(idChofer)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
    return repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstado(idChofer, EstadoRuta.EN_CURSO)
            .or(() -> repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstado(idChofer, EstadoRuta.PROGRAMADA))
            .map(this::toDto);
  }

  @Transactional
  public void iniciarRuta(UUID idChofer) {
    Ruta rutaActual = rutaDelChoferPorEstado(idChofer, EstadoRuta.PROGRAMADA);
    rutaActual = gestorRutas.obtenerRutaActualizada(rutaActual.getIdRuta());

    Ruta rutaConEvento = gestorPublicacionEventos.publicarInicioRuta(rutaActual);
    repoRutas.save(rutaConEvento);

    gestorRutas.guardarItemsDeRuta(rutaConEvento);

    rutaActual = gestorRutas.obtenerRutaActualizada(rutaActual.getIdRuta());
    rutaActual.setEstado(EstadoRuta.EN_CURSO);
    if (rutaActual.getCamionAsignado() != null) {
      rutaActual.getCamionAsignado().ocupado();
    }
    repoRutas.save(rutaActual);

    Chofer chofer = repoChoferes.findById(idChofer)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
    chofer.ocupado();
    repoChoferes.save(chofer);

    if (rutaActual.getCamionAsignado() != null) {
      String patente = rutaActual.getCamionAsignado().getPatente();
      Camion camionDeRuta = (patente != null)
              ? repoCamiones.findById(patente).orElse(rutaActual.getCamionAsignado())
              : rutaActual.getCamionAsignado();
      camionDeRuta.ocupado();
      repoCamiones.save(camionDeRuta);
    }

    log.info("Ruta iniciada chofer={} ruta={} camion={}", idChofer,
        rutaActual.getIdRuta(),
        rutaActual.getCamionAsignado() != null ? rutaActual.getCamionAsignado().getPatente() : null);
  }

  @Transactional
  public void terminarRuta(UUID idChofer) {
    Ruta rutaActual = rutaDelChoferPorEstado(idChofer, EstadoRuta.EN_CURSO);
    rutaActual = gestorRutas.obtenerRutaActualizada(rutaActual.getIdRuta());

    boolean recepcionPendienteDeCierre = rutaActual.getParadas().stream()
            .flatMap(parada -> parada.getItems().stream())
            .anyMatch(item -> item.getEstado() == EstadoEntrega.RECIBIDA);
    if (recepcionPendienteDeCierre) {
      throw new IllegalStateException("No se puede finalizar la ruta: cerrá primero las entregas cuya recepción confirmó la entidad.");
    }

    for (Parada parada : rutaActual.getParadas()) {
      for (ItemEntrega item : parada.getItems()) {
        if (item.getEstado() == EstadoEntrega.ENTREGADA) {
          gestorRutas.eliminarItemSiExiste(item.getIdDonacion());
        } else if (item.getEstado() != EstadoEntrega.PENDIENTE) {
          gestorPublicacionEventos.publicarReingresoDeposito(item);
        }
      }
    }

    Chofer chofer = repoChoferes.findById(idChofer).orElse(null);
    if (chofer == null && rutaActual.getCamionAsignado() != null) {
      chofer = rutaActual.getCamionAsignado().getChofer();
    }
    if (chofer != null) {
      chofer.disponible();
      repoChoferes.save(chofer);
    }

    if (rutaActual.getCamionAsignado() != null) {
      String patente = rutaActual.getCamionAsignado().getPatente();
      Camion camionDeRuta = (patente != null)
              ? repoCamiones.findById(patente).orElse(rutaActual.getCamionAsignado())
              : rutaActual.getCamionAsignado();
      gestorCamiones.resetearCamion(camionDeRuta);
      repoCamiones.save(camionDeRuta);
    }

    rutaActual.setEstado(EstadoRuta.FINALIZADA);
    repoRutas.save(rutaActual);
  }

  private Ruta rutaDelChoferPorEstado(UUID idChofer, EstadoRuta estado) {
    Chofer chofer = repoChoferes.findById(idChofer)
            .orElseThrow(() -> new RecursoNoEncontradoException("Chofer no encontrado"));
    return repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstado(chofer.getIdChofer(), estado)
            .orElseThrow(() -> new IllegalStateException(
                    "No se encontró una ruta en estado " + estado + " para el chofer " + idChofer));
  }

  /** Arma el DTO con el depósito configurado (override en base o default por entorno). */
  private RutaDTO toDto(Ruta ruta) {
    RutaDTO dto = new RutaDTO().aplicar(ruta);
    double latitud = configuracion.decimal(ConfiguracionService.DEPOSITO_LATITUD, depositoLatitud);
    double longitud = configuracion.decimal(ConfiguracionService.DEPOSITO_LONGITUD, depositoLongitud);
    String etiqueta = configuracion.obtener(ConfiguracionService.DEPOSITO_ETIQUETA, depositoEtiqueta);
    dto.setDeposito(new DepositoDTO(latitud, longitud, etiqueta));
    return dto;
  }
}
