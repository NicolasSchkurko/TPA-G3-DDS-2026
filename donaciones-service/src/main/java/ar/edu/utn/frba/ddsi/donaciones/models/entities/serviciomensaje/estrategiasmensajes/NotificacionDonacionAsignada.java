package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiasmensajes;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje.EstrategiaMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;

@Component
public class NotificacionDonacionAsignada extends EstrategiaMensaje {

    public NotificacionDonacionAsignada(
            ServicioNotificaciones servicioNotificaciones) {

        super(servicioNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.DONACION_ASIGNADA;
    }

    @Override
    public void ejecutar(Object datos) {

        Donacion donacion = (Donacion) datos;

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

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                donacion.getEntidad().getPersonaJuridica().getMediosDeContacto(),
                mensaje
        );

        servicioNotificaciones.enviarNotificacionAMediosDeContacto(
                donacion.getDonante().getPersona().getMediosDeContacto(),
                mensaje
        );
    }
}
