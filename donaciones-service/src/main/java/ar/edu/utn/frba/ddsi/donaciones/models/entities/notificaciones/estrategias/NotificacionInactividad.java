package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionDonanteDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionInactividad extends EstrategiaNotificacionBase<NotificacionDonanteDatos> {

    public NotificacionInactividad(
            EnvioDeNotificaciones envioDeNotificaciones) {

        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.INACTIVIDAD_PERSONA_DONANTE;
    }

    @Override
    public Class<NotificacionDonanteDatos> getTipoDatos() {
        return NotificacionDonanteDatos.class;
    }

    @Override
    public void ejecutar(NotificacionDonanteDatos datos) {

        Donante persona = datos.getDonante();

        Mensaje mensaje = new Mensaje(
                "Inactividad del perfil",
                String.format(
                        "%s, ¡te extrañamos! Hace más de 20 días que no registras actividad. Tu ayuda es muy valiosa.",
                        persona.getPersona().getNombreDeUsuario()
                ),
                TipoDeMensaje.ALERTA
        );

        envioDeNotificaciones.enviarNotificacionAMedioPredeterminado(
                datos.getContactoDonante(),
                mensaje
        );
    }
}
