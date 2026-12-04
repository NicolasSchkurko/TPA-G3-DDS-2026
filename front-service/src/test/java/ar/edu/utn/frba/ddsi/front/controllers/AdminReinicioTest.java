package ar.edu.utn.frba.ddsi.front.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import ar.edu.utn.frba.ddsi.front.clients.ConfiguracionApiClient;
import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.clients.LogisticasClient;
import ar.edu.utn.frba.ddsi.front.clients.NotificacionesServicioClient;
import ar.edu.utn.frba.ddsi.front.services.AdminResumenService;
import ar.edu.utn.frba.ddsi.front.services.ReiniciadorFront;
import ar.edu.utn.frba.ddsi.front.services.SeguimientoTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@DisplayName("Reinicio de servicios desde el panel")
class AdminReinicioTest {

    private final ConfiguracionApiClient configuracionApiClient = mock(ConfiguracionApiClient.class);
    private final ReiniciadorFront reiniciadorFront = mock(ReiniciadorFront.class);

    private AdminController controller() {
        return new AdminController(
                mock(LogisticasClient.class),
                mock(DonacionesClient.class),
                mock(AdminResumenService.class),
                mock(SeguimientoTokenService.class),
                mock(KeycloakRegistrationClient.class),
                mock(NotificacionesServicioClient.class),
                configuracionApiClient,
                reiniciadorFront,
                "http://localhost:8080",
                "http://localhost:3000");
    }

    @Test
    @DisplayName("Un backend recibe el POST de reinicio y el panel informa el éxito")
    void reiniciaUnBackend() {
        RedirectAttributesModelMap attrs = new RedirectAttributesModelMap();

        String vista = controller().reiniciarServicio("incentivos", attrs);

        assertThat(vista).isEqualTo("redirect:/admin/configuraciones");
        verify(configuracionApiClient).reiniciar("incentivos");
        verifyNoInteractions(reiniciadorFront);
        assertThat(attrs.getFlashAttributes().get("exito").toString()).contains("incentivos");
    }

    @Test
    @DisplayName("El front se reinicia a sí mismo y avisa del deslogueo")
    void reiniciaElFront() {
        RedirectAttributesModelMap attrs = new RedirectAttributesModelMap();

        String vista = controller().reiniciarServicio("front", attrs);

        assertThat(vista).isEqualTo("redirect:/admin/configuraciones");
        verify(reiniciadorFront).reiniciar();
        verifyNoInteractions(configuracionApiClient);
        assertThat(attrs.getFlashAttributes().get("exito").toString())
                .contains("sesión");
    }
}
