package ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas;

import ar.edu.utn.frba.ddsi.incentivos.exceptions.DatosInvalidosException;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Resuelve la estrategia de destacadas por nombre.
 */
@Component
public class FabricaEstrategiasDestacadas {

    private final Map<String, EstrategiaDestacadas> estrategias;

    public FabricaEstrategiasDestacadas(List<EstrategiaDestacadas> registradas) {
        this.estrategias = registradas.stream()
                .collect(Collectors.toUnmodifiableMap(
                        EstrategiaDestacadas::nombre,
                        Function.identity()));
    }

    public EstrategiaDestacadas obtener(String nombre) {
        EstrategiaDestacadas estrategia = estrategias.get(nombre);
        if (estrategia == null) {
            throw new DatosInvalidosException(
                    "La estrategia de destacadas '" + nombre + "' no existe. Opciones: "
                            + String.join(", ", estrategias.keySet().stream().sorted().toList()));
        }
        return estrategia;
    }
}
