package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionViajeDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

@Component
public class NotificacionViaje implements EstrategiaNotificacion<NotificacionViajeDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionViaje(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    @Override
    public Class<NotificacionViajeDatos> getTipoDatos() {
        return NotificacionViajeDatos.class;
    }

    @Override
    public void ejecutar(NotificacionViajeDatos dto) {

        Mensaje mensaje = new Mensaje(
                "Nueva Donación En Viaje",
                String.format(
                        "La/s donación/es se encuentra/n en viaje. Sigue la entrega: %s",
                        dto.urlRuta()
                ),
                TipoDeMensaje.CAMBIO_ESTADO
        );
        mensaje.setUrlMapa(dto.urlRuta());

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.contactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.contactoEntidad(),
                mensaje
        );
    }
}
