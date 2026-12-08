package ar.edu.utn.frba.ddsi.incentivos.services.destacadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.incentivos.exceptions.DatosInvalidosException;
import java.util.List;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.EstrategiaDestacadas;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.FabricaEstrategiasDestacadas;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FabricaEstrategiasDestacadas: resolución por nombre")
class FabricaEstrategiasDestacadasTest {

    private static EstrategiaDestacadas estrategia(String nombre) {
        EstrategiaDestacadas estrategia = mock(EstrategiaDestacadas.class);
        when(estrategia.nombre()).thenReturn(nombre);
        return estrategia;
    }

    @Test
    @DisplayName("devuelve la estrategia registrada con ese nombre")
    void resuelvePorNombre() {
        EstrategiaDestacadas recientes = estrategia("recientes");
        FabricaEstrategiasDestacadas fabrica =
                new FabricaEstrategiasDestacadas(List.of(estrategia("mision"), recientes));

        assertThat(fabrica.obtener("recientes")).isSameAs(recientes);
    }

    @Test
    @DisplayName("una estrategia desconocida lista las opciones disponibles")
    void rechazaNombreDesconocido() {
        FabricaEstrategiasDestacadas fabrica = new FabricaEstrategiasDestacadas(
                List.of(estrategia("mision"), estrategia("magnitud")));

        assertThatThrownBy(() -> fabrica.obtener("otra"))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("magnitud, mision");
    }

    @Test
    @DisplayName("dos estrategias con el mismo nombre rompen al construir la fábrica")
    void rechazaNombresDuplicados() {
        assertThatThrownBy(() -> new FabricaEstrategiasDestacadas(
                List.of(estrategia("mision"), estrategia("mision"))))
                .isInstanceOf(IllegalStateException.class);
    }
}
