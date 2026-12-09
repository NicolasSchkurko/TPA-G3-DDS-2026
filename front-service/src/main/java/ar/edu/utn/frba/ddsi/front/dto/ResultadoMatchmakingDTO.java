package ar.edu.utn.frba.ddsi.front.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** Resultado del asignador para una donación: la donación en cuestión y el ranking de entidades candidatas.
 * Espejo del ResultadoMatchmakingDTO de donaciones-service. */
@Getter
@Setter
@NoArgsConstructor
public class ResultadoMatchmakingDTO {

    private DonacionDTO donacion;
    private List<PropuestaAsignacionDTO> propuestasOrdenadas = new ArrayList<>();

    /** true cuando la propuesta apareció en todos los algoritmos (ranking de intersección). */
    private boolean huboCoincidenciaTotal;

    public int cantidadPropuestas() {
        return propuestasOrdenadas == null ? 0 : propuestasOrdenadas.size();
    }
}
