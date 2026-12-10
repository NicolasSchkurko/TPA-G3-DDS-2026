package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiasmensajes;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje.EstrategiaMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionRegistroPersona extends EstrategiaMensaje {

    public NotificacionRegistroPersona(
            ServicioNotificaciones servicioNotificaciones) {
        super(servicioNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.REGISTRO_PERSONA;
    }

    @Override
    public void ejecutar(Object datos) {

        Donante persona = (Donante) datos;

        Mensaje mensaje = new Mensaje(
                "Nuevo Registro en DonaTrack",
                "Gracias por registrarte en DonaTrack.",
                TipoDeMensaje.BIENVENIDA
        );

        servicioNotificaciones.enviarNotificacionAMedioPredeterminado(
                persona.getPersona().getMediosDeContacto(),
                mensaje
        );
    }
}
