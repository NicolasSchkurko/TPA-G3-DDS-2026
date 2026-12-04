package ar.edu.utn.frba.ddsi.notificaciones.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ConfiguracionService;
import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ReiniciadorDeServicio;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class ConfiguracionControllerTest {

    @Test
    void elReinicioResponde202YDelegaEnElReiniciador() {
        ReiniciadorDeServicio reiniciador = mock(ReiniciadorDeServicio.class);
        ConfiguracionController controller = new ConfiguracionController(
                mock(ConfiguracionService.class), reiniciador);

        ResponseEntity<Void> respuesta = controller.reiniciar();

        assertEquals(202, respuesta.getStatusCode().value());
        verify(reiniciador).reiniciar();
    }
}
