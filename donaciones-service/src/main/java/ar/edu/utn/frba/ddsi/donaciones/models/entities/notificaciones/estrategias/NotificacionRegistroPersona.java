package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionRegistroPersonaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

@Component
public class NotificacionRegistroPersona implements EstrategiaNotificacion<NotificacionRegistroPersonaDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionRegistroPersona(
            EnvioDeNotificaciones envioDeNotificaciones) {
        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    @Override
    public Class<NotificacionRegistroPersonaDatos> getTipoDatos() {
        return NotificacionRegistroPersonaDatos.class;
    }

    @Override
    public void ejecutar(NotificacionRegistroPersonaDatos datos) {

        Mensaje mensaje = new Mensaje(
                "Nuevo Registro en DonaTrack",
                "Gracias por registrarte en DonaTrack.",
                TipoDeMensaje.BIENVENIDA
        );

        envioDeNotificaciones.enviarNotificacionAMedioPredeterminado(
                datos.contactoDonante(),
                mensaje
        );
    }
}
