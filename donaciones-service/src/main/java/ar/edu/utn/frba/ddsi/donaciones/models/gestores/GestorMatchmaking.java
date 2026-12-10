package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.PropuestaAsignacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.ResultadoMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeResultadosMatchmaking;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class GestorMatchmaking {
    private RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking;

    public GestorMatchmaking(RepositorioDeResultadosMatchmaking repositorioDeResultadosMatchmaking) {
        this.repositorioDeResultadosMatchmaking = repositorioDeResultadosMatchmaking;
    }

    /** Devuelve la propuesta que el operador eligio por su posicion, tal como la devolvio GET
     * /donaciones/pendientes. */
    public PropuestaAsignacion obtenerPropuestaSeleccionadaParaDonacion(UUID donacionId, Integer posicion) {
        ResultadoMatchmaking resultado = repositorioDeResultadosMatchmaking
                .findByDonacionId(donacionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No hay resultado de matchmaking para la donacion " + donacionId
                ));

        // posicion es 1-based: la setean los algoritmos y la expone PropuestaAsignacionDTO.
        // Indexar con get(posicion) desfasaba la selección en uno.
        int size = resultado.getPropuestasOrdenadas().size();
        if (posicion == null || posicion < 1 || posicion > size) {
            throw new IllegalArgumentException("Posición de propuesta inválida");
        }

        PropuestaAsignacion propuesta = resultado.getPropuestasOrdenadas().get(posicion - 1);
        return  propuesta;
    }
}
