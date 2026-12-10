package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiasmensajes;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.datosmensajes.NotificacionViajeDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje.EstrategiaMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionViaje extends EstrategiaMensaje {

    public NotificacionViaje(
            ServicioNotificaciones servicioNotificaciones) {

        super(servicioNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.DONACION_EN_VIAJE;
    }

    @Override
    public void ejecutar(Object datos) {

        NotificacionViajeDatos dto =
                (NotificacionViajeDatos) datos;

        Mensaje mensaje = new Mensaje(
                "Nueva Donación En Viaje",
                String.format(
                        "La/s donación/es se encuentra/n en viaje. Sigue la entrega: %s",
                        dto.getUrlRuta()
                ),
                TipoDeMensaje.CAMBIO_ESTADO
        );
        mensaje.setUrlMapa(dto.getUrlRuta());

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoDonante(),
                mensaje
        );

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                dto.getContactoEntidad(),
                mensaje
        );
    }
}
