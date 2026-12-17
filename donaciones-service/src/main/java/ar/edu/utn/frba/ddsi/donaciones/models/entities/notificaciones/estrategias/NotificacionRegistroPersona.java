package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionDonanteDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionRegistroPersona extends EstrategiaNotificacionBase<NotificacionDonanteDatos> {

    public NotificacionRegistroPersona(
            EnvioDeNotificaciones envioDeNotificaciones) {
        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.REGISTRO_PERSONA;
    }

    @Override
    public Class<NotificacionDonanteDatos> getTipoDatos() {
        return NotificacionDonanteDatos.class;
    }

    @Override
    public void ejecutar(NotificacionDonanteDatos datos) {

        Mensaje mensaje = new Mensaje(
                "Nuevo Registro en DonaTrack",
                "Gracias por registrarte en DonaTrack.",
                TipoDeMensaje.BIENVENIDA
        );

        envioDeNotificaciones.enviarNotificacionAMedioPredeterminado(
                datos.getContactoDonante(),
                mensaje
        );
    }
}
