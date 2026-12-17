package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.EstrategiaNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionDonacionAsignada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaCompletada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaFallida;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionInactividad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionRegistroPersona;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionViaje;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

@DisplayName("FabricaEstrategiasNotificacion")
class FabricaEstrategiasNotificacionTest {

    private static List<EstrategiaNotificacion<?>> todas(EnvioDeNotificaciones envio) {
        return new ArrayList<>(List.of(
                new NotificacionDonacionAsignada(envio),
                new NotificacionEntregaCompletada(envio),
                new NotificacionEntregaFallida(envio),
                new NotificacionInactividad(envio),
                new NotificacionRegistroPersona(envio),
                new NotificacionViaje(envio)));
    }

    @Test
    @DisplayName("Falla al construirse si falta la estrategia de algún tipo de datos")
    void fallaSiFaltaUnaEstrategia() {
        List<EstrategiaNotificacion<?>> incompletas = todas(mock(EnvioDeNotificaciones.class));
        incompletas.removeIf(e -> e.getTipoDatos().getSimpleName().equals("NotificacionViajeDatos"));

        assertThrows(IllegalStateException.class, () -> new FabricaEstrategiasNotificacion(incompletas));
    }

    @Test
    @DisplayName("Falla al construirse si hay dos estrategias para el mismo tipo de datos")
    void fallaSiHayEstrategiaDuplicada() {
        EnvioDeNotificaciones envio = mock(EnvioDeNotificaciones.class);
        List<EstrategiaNotificacion<?>> duplicadas = todas(envio);
        duplicadas.add(new NotificacionRegistroPersona(envio));

        assertThrows(IllegalStateException.class, () -> new FabricaEstrategiasNotificacion(duplicadas));
    }

    @Test
    @DisplayName("Rechaza datos nulos")
    void rechazaDatosNulos() {
        FabricaEstrategiasNotificacion fabrica =
                new FabricaEstrategiasNotificacion(todas(mock(EnvioDeNotificaciones.class)));

        assertThrows(IllegalArgumentException.class, () -> fabrica.ejecutar(null));
    }
}
