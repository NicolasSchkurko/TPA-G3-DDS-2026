package ar.edu.utn.frba.ddsi.donaciones.dto.personadonante;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.formulario.Formulario;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

// Resumen de lectura de Formulario: permite identificar y borrar formularios con el mínimo de datos.
@Getter
@Setter
public class FormularioResumenDTO {
  private UUID id;
  private UUID donanteId;
  private LocalDate fechaRealizacion;

  public static FormularioResumenDTO from(Formulario formulario) {
    if (formulario == null) {
        return null;
    }
    FormularioResumenDTO dto = new FormularioResumenDTO();
    dto.setId(formulario.getId());
    dto.setDonanteId(formulario.getDonante() != null ? formulario.getDonante().getId() : null);
    dto.setFechaRealizacion(formulario.getFechaRealizacion());
    return dto;
  }
}
