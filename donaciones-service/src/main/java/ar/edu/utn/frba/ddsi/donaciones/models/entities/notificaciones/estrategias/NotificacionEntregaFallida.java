package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaFallidaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

@Component
public class NotificacionEntregaFallida implements EstrategiaNotificacion<NotificacionEntregaFallidaDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionEntregaFallida(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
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
                dto.contactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.contactoEntidad(),
                mensaje
        );

        dto.contactosAdmin().forEach(
                contacto ->
                        envioDeNotificaciones.enviarNotificacionAMedioDeContacto(
                                contacto,
                                mensaje
                        ));
    }
}
