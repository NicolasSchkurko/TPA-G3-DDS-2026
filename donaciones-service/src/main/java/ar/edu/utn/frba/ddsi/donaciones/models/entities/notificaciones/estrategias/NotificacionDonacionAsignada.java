package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionDonacionAsignadaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;

@Component
public class NotificacionDonacionAsignada implements EstrategiaNotificacion<NotificacionDonacionAsignadaDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionDonacionAsignada(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    @Override
    public Class<NotificacionDonacionAsignadaDatos> getTipoDatos() {
        return NotificacionDonacionAsignadaDatos.class;
    }

    @Override
    public void ejecutar(NotificacionDonacionAsignadaDatos datos) {

        Donacion donacion = datos.donacion();

        Mensaje mensaje = new Mensaje(
                "Nueva donación asignada",
                String.format(
                        "Una donación ya tiene entidad beneficiaria asignada.%n%n"
                                + "Entidad: %s%n"
                                + "Donación: %s%n"
                                + "Cantidad de bienes: %d%n"
                                + "Fecha de entrega: %s",
                        donacion.getEntidad().getPersonaJuridica().getRazonSocial(),
                        EstrategiaNotificacion.valorOTexto(donacion.getDescripcion(), "sin descripción"),
                        donacion.sumaCantidadBienes(),
                        donacion.getFechaEntrega() != null
                                ? donacion.getFechaEntrega().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                                : "a confirmar"
                ),
                TipoDeMensaje.CAMBIO_ESTADO
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                datos.contactoEntidad(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                datos.contactoDonante(),
                mensaje
        );
    }
}
