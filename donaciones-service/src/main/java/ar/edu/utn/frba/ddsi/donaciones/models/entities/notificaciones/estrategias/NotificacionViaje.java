package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionViajeDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionViaje extends EstrategiaNotificacionBase<NotificacionViajeDatos> {

    public NotificacionViaje(
            EnvioDeNotificaciones envioDeNotificaciones) {

        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.DONACION_EN_VIAJE;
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
                        dto.getUrlRuta()
                ),
                TipoDeMensaje.CAMBIO_ESTADO
        );
        mensaje.setUrlMapa(dto.getUrlRuta());

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoEntidad(),
                mensaje
        );
    }
}
