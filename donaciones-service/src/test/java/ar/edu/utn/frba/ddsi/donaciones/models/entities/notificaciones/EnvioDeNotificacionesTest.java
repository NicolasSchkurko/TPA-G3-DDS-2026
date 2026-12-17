package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones;

import ar.edu.utn.frba.ddsi.donaciones.clients.NotificacionesClient;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnvioDeNotificacionesTest {

    @Test
    void elDtoPublicadoIncluyeElUrlMapa() {
        NotificacionesClient client = mock(NotificacionesClient.class);
        EnvioDeNotificaciones servicio = new EnvioDeNotificaciones(client);
        MedioDeContacto medio = mock(MedioDeContacto.class);
        when(medio.getTipo()).thenReturn("EMAIL");
        when(medio.getValor()).thenReturn("ana@test.com");
        Mensaje mensaje = new Mensaje("Ruta", "En viaje", TipoDeMensaje.CAMBIO_ESTADO);
        mensaje.setUrlMapa("https://mapa/1");

        servicio.enviarNotificacion(medio, mensaje);

        ArgumentCaptor<NotificacionDTO> captor = ArgumentCaptor.forClass(NotificacionDTO.class);
        verify(client).enviarNotificacion(captor.capture());
        assertEquals("https://mapa/1", captor.getValue().getUrlMapa());
        assertEquals("email", captor.getValue().getMedioDeContacto());
    }
}
