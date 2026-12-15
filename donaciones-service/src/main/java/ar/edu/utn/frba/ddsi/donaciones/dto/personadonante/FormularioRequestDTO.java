package ar.edu.utn.frba.ddsi.donaciones.dto.personadonante;

import ar.edu.utn.frba.ddsi.donaciones.dto.donaciones.BienResumenDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class FormularioRequestDTO {
  @NotNull(message = "El formulario requiere el id del donante")
  private UUID idDonante;

  // @Valid hace que cada BienResumenDTO de la lista también se valide.
  @Valid
  private List<BienResumenDTO> bienes;

  private List<String> imagenes;

  // Obligatoria: es la fechaEntrega que va a incentivos y la que usan SubAtendidos y NecesidadRecurrente para
  // sus ventanas.
  @NotNull(message = "El formulario requiere la fecha de realización")
  private LocalDate fechaRealizacion;

  // Por defecto (ausente o DONANTE) la donación nace en PENDIENTE_INGRESO; solo ADMIN explícito la crea en EN_DEPOSITO.
  private String origen;
}