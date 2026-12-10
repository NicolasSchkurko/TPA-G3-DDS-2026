package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiasmensajes;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.datosmensajes.NotificacionEntregaFallidaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje.EstrategiaMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionEntregaFallida extends EstrategiaMensaje {
    public NotificacionEntregaFallida(
            ServicioNotificaciones servicioNotificaciones) {

        super(servicioNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.ENTREGA_NO_RECIBIDA;
    }

    @Override
    public void ejecutar(Object datos) {

        NotificacionEntregaFallidaDatos dto =
                (NotificacionEntregaFallidaDatos) datos;

        Mensaje mensaje = new Mensaje(
                "Entrega Fallida",
                "Lo sentimos, la entrega ha fallado.",
                TipoDeMensaje.CAMBIO_ESTADO
        );

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoDonante(),
                mensaje
        );

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoEntidad(),
                mensaje
        );

        dto.getContactosAdmin().forEach(
                contacto ->
                        servicioNotificaciones.enviarNotificacionAMedioDeContacto(
                                contacto,
                                mensaje
                        ));
    }
}
