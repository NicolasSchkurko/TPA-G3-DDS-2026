package ar.edu.utn.frba.ddsi.logisticas.models.entities.planificadorderutas.proveedorrutasexterno;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import java.util.List;

public interface ProveedorRutasExterno {

  void solicitarPlanificacion(List<ItemEntrega> lote, List<Camion> camionesDisponibles);
}