package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiasmensajes;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje.EstrategiaMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionInactividad extends EstrategiaMensaje {

    public NotificacionInactividad(
            ServicioNotificaciones servicioNotificaciones) {

        super(servicioNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.INACTIVIDAD_PERSONA_DONANTE;
    }

    @Override
    public void ejecutar(Object datos) {

        Donante persona =
                (Donante) datos;

        Mensaje mensaje = new Mensaje(
                "Inactividad del perfil",
                String.format(
                        "%s, ¡te extrañamos! Hace más de 20 días que no registras actividad. Tu ayuda es muy valiosa.",
                        persona.getPersona().getNombreDeUsuario()
                ),
                TipoDeMensaje.ALERTA
        );

        servicioNotificaciones.enviarNotificacionAMedioPredeterminado(
                persona.getPersona().getMediosDeContacto(),
                mensaje
        );
    }
}
