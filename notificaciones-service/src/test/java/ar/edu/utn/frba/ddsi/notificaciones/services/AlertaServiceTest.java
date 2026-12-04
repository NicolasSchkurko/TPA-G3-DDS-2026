package ar.edu.utn.frba.ddsi.notificaciones.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.notificaciones.dto.Notificaciones.SolicitudNotificacionDTO;
import ar.edu.utn.frba.ddsi.notificaciones.dto.alertas.AlertaWebhookDTO;
import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ConfiguracionService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AlertaServiceTest {

    private final NotificadorService notificador = mock(NotificadorService.class);

    private static ConfiguracionService configuracionConCorreosPorDefecto() {
        ConfiguracionService configuracion = mock(ConfiguracionService.class);
        when(configuracion.obtener(any(String.class), any(String.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(1));
        return configuracion;
    }

    @Test
    void encolaUnaNotificacionPorCadaDestinatario() {
        AlertaService service = new AlertaService(notificador, configuracionConCorreosPorDefecto(),
                "admin1@tpa.com, admin2@tpa.com");

        int encoladas = service.procesar(webhook("firing", "2026-11-29T10:00:00Z", "abc123"));

        assertThat(encoladas).isEqualTo(2);
        ArgumentCaptor<SolicitudNotificacionDTO> captor =
                ArgumentCaptor.forClass(SolicitudNotificacionDTO.class);
        verify(notificador, times(2)).procesarSolicitudDeNotificacion(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(SolicitudNotificacionDTO::getDireccionDeContacto)
                .containsExactly("admin1@tpa.com", "admin2@tpa.com");
        assertThat(captor.getAllValues())
                .extracting(SolicitudNotificacionDTO::getMedioDeContacto)
                .containsOnly("email");
        assertThat(captor.getAllValues().get(0).getAsuntoMensaje())
                .contains("FIRING").contains("ServicioCaido").contains("donaciones-service");
    }

    @Test
    void elMismoEpisodioUsaLaMismaClaveYUnNuevoInicioUsaOtra() {
        AlertaService service = new AlertaService(notificador, configuracionConCorreosPorDefecto(),
                "admin@tpa.com");

        service.procesar(webhook("firing", "2026-11-29T10:00:00Z", "abc123"));
        service.procesar(webhook("firing", "2026-11-29T10:00:00Z", "abc123"));
        service.procesar(webhook("firing", "2026-11-29T12:00:00Z", "abc123"));

        ArgumentCaptor<SolicitudNotificacionDTO> captor =
                ArgumentCaptor.forClass(SolicitudNotificacionDTO.class);
        verify(notificador, times(3)).procesarSolicitudDeNotificacion(captor.capture());
        List<String> ids = captor.getAllValues().stream()
                .map(SolicitudNotificacionDTO::getIdSolicitud)
                .toList();
        assertThat(ids.get(0)).isEqualTo(ids.get(1));
        assertThat(ids.get(2)).isNotEqualTo(ids.get(0));
    }

    @Test
    void sinDestinatariosNoEncolaNada() {
        AlertaService service = new AlertaService(notificador, configuracionConCorreosPorDefecto(), "");

        assertThat(service.procesar(webhook("firing", "2026-11-29T10:00:00Z", "abc123"))).isZero();
        verifyNoInteractions(notificador);
    }

    private AlertaWebhookDTO webhook(String status, String startsAt, String fingerprint) {
        AlertaWebhookDTO.Alerta alerta = new AlertaWebhookDTO.Alerta();
        alerta.setStatus(status);
        alerta.setStartsAt(startsAt);
        alerta.setFingerprint(fingerprint);
        alerta.setLabels(Map.of(
                "alertname", "ServicioCaido",
                "application", "donaciones-service",
                "severity", "critical",
                "equipo", "app"));
        alerta.setAnnotations(Map.of(
                "summary", "donaciones-service no responde",
                "description", "El target lleva 2 minutos caido."));

        AlertaWebhookDTO webhook = new AlertaWebhookDTO();
        webhook.setStatus(status);
        webhook.setAlerts(List.of(alerta));
        webhook.setExternalURL("https://grafana.example.com");
        return webhook;
    }
}
