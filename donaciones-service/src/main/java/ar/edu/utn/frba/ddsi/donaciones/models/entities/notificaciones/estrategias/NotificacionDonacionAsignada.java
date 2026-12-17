package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionDonacionAsignadaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;

@Component
public class NotificacionDonacionAsignada extends EstrategiaNotificacionBase<NotificacionDonacionAsignadaDatos> {

    public NotificacionDonacionAsignada(
            EnvioDeNotificaciones envioDeNotificaciones) {

        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.DONACION_ASIGNADA;
    }

    @Override
    public Class<NotificacionDonacionAsignadaDatos> getTipoDatos() {
        return NotificacionDonacionAsignadaDatos.class;
    }

    @Override
    public void ejecutar(NotificacionDonacionAsignadaDatos datos) {

        Donacion donacion = datos.getDonacion();

        Mensaje mensaje = new Mensaje(
                "Nueva donación asignada",
                String.format(
                        "Una donación ya tiene entidad beneficiaria asignada.%n%n"
                                + "Entidad: %s%n"
                                + "Donación: %s%n"
                                + "Cantidad de bienes: %d%n"
                                + "Fecha de entrega: %s",
                        donacion.getEntidad().getPersonaJuridica().getRazonSocial(),
                        valorOTexto(donacion.getDescripcion(), "sin descripción"),
                        donacion.sumaCantidadBienes(),
                        donacion.getFechaEntrega() != null
                                ? donacion.getFechaEntrega().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                                : "a confirmar"
                ),
                TipoDeMensaje.CAMBIO_ESTADO
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                datos.getContactoEntidad(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                datos.getContactoDonante(),
                mensaje
        );
    }
}
