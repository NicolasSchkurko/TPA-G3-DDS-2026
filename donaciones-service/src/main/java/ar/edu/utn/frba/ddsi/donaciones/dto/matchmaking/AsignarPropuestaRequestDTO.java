package ar.edu.utn.frba.ddsi.donaciones.dto.matchmaking;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AsignarPropuestaRequestDTO {
    @NotNull
    private UUID donacionId;
    @NotNull
    private Integer posicionPropuesta;
}