package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionInactividadDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

@Component
public class NotificacionInactividad implements EstrategiaNotificacion<NotificacionInactividadDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionInactividad(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    @Override
    public Class<NotificacionInactividadDatos> getTipoDatos() {
        return NotificacionInactividadDatos.class;
    }

    @Override
    public void ejecutar(NotificacionInactividadDatos datos) {

        Donante persona = datos.donante();

        Mensaje mensaje = new Mensaje(
                "Inactividad del perfil",
                String.format(
                        "%s, ¡te extrañamos! Hace más de 20 días que no registras actividad. Tu ayuda es muy valiosa.",
                        persona.getPersona().getNombreDeUsuario()
                ),
                TipoDeMensaje.ALERTA
        );

        envioDeNotificaciones.enviarNotificacionAMedioPredeterminado(
                datos.contactoDonante(),
                mensaje
        );
    }
}
