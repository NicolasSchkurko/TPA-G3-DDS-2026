package ar.edu.utn.frba.ddsi.logisticas.dto.entrega;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ActualizacionEntregaDTO {
  private String estado; // "EN_CAMINO", "RECIBIDA", "ENTREGADA", "NO_RECIBIDA", "PENDIENTE"
  private String fotoUrl; // Requerido si es RECIBIDA o ENTREGADA
  private String justificacion; // Requerido si es NO_RECIBIDA
}
