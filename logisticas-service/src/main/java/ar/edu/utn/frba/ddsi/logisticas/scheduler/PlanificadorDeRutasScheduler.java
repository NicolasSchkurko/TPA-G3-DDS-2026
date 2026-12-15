package ar.edu.utn.frba.ddsi.logisticas.scheduler;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.planificadorderutas.PlanificadorDeRutas;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.planificadorderutas.proveedorrutasexterno.ProveedorRutasExterno;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PlanificadorDeRutasScheduler {

  private static final Logger log = LoggerFactory.getLogger(PlanificadorDeRutasScheduler.class);

  public static final String ZONA_PLANIFICACION = "America/Argentina/Buenos_Aires";
  private final RepositorioItemEntrega repoItemEntrega;
  private final RepositorioCamiones repoCamiones;
  private final RepositorioRutas repoRutas;
  private final PlanificadorDeRutas planificadorDominio;

  public PlanificadorDeRutasScheduler(
          ProveedorRutasExterno proveedorExterno,
          RepositorioItemEntrega repoItemEntrega,
          RepositorioCamiones repoCamiones,
          RepositorioRutas repoRutas) {
    this.planificadorDominio = new PlanificadorDeRutas();
    this.planificadorDominio.setProveedorExterno(proveedorExterno);
    this.repoItemEntrega = repoItemEntrega;
    this.repoCamiones = repoCamiones;
    this.repoRutas = repoRutas;
  }

  public void iniciarPlanificacionAutomatica() {
    List<ItemEntrega> itemsPendientes;
    List<Camion> camionesDisponibles;

    try {
      List<Ruta> rutasActivas = repoRutas
              .findByEstadoIn(List.of(EstadoRuta.PROGRAMADA, EstadoRuta.EN_CURSO));
      Set<UUID> idsItemsEnRutasActivas = rutasActivas.stream()
              .flatMap(ruta -> ruta.obtenerTodosLosItems().stream())
              .map(ItemEntrega::getIdDonacion)
              .filter(Objects::nonNull)
              .collect(Collectors.toSet());
      Set<String> patentesEnRutasActivas = rutasActivas.stream()
              .map(Ruta::getCamionAsignado)
              .filter(Objects::nonNull)
              .map(Camion::getPatente)
              .filter(Objects::nonNull)
              .map(String::toUpperCase)
              .collect(Collectors.toSet());

      itemsPendientes = repoItemEntrega.findByEstado(EstadoEntrega.PENDIENTE).stream()
              .filter(item -> !idsItemsEnRutasActivas.contains(item.getIdDonacion()))
              .collect(Collectors.toList());

      camionesDisponibles = repoCamiones.findAll().stream()
              .filter(Camion::getDisponible)
              .filter(camion -> camion.getPatente() == null
                      || !patentesEnRutasActivas.contains(camion.getPatente().toUpperCase()))
              .collect(Collectors.toList());

    } catch (Exception e) {
      log.error("No se pudo leer las donaciones pendientes ni los camiones, no se planifica hoy", e);
      return;
    }

    if (itemsPendientes.isEmpty()) {
      log.info("No hay donaciones pendientes para planificar hoy");
      return;
    }

    planificadorDominio.iniciarPlanificacion(itemsPendientes, camionesDisponibles);
  }
}
