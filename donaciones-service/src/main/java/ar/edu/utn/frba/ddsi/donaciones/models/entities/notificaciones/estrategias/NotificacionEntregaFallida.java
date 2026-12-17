package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaFallidaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionEntregaFallida extends EstrategiaNotificacionBase<NotificacionEntregaFallidaDatos> {
    public NotificacionEntregaFallida(
            EnvioDeNotificaciones envioDeNotificaciones) {

        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.ENTREGA_NO_RECIBIDA;
    }

    @Override
    public Class<NotificacionEntregaFallidaDatos> getTipoDatos() {
        return NotificacionEntregaFallidaDatos.class;
    }

    @Override
    public void ejecutar(NotificacionEntregaFallidaDatos dto) {

        Mensaje mensaje = new Mensaje(
                "Entrega Fallida",
                "Lo sentimos, la entrega ha fallado.",
                TipoDeMensaje.CAMBIO_ESTADO
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoEntidad(),
                mensaje
        );

        dto.getContactosAdmin().forEach(
                contacto ->
                        envioDeNotificaciones.enviarNotificacionAMedioDeContacto(
                                contacto,
                                mensaje
                        ));
    }
}
