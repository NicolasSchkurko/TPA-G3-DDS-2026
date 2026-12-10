package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.mensaje.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.TipoEventoNotificacion;

/** Estrategia de notificación (patrón Strategy): cada implementación encapsula la
 *  construcción del mensaje, los destinatarios y el envío por ServicioNotificaciones. */

public interface EstrategiaNotificacion {

    TipoEventoNotificacion getTipoEvento();

    void ejecutar(Object datos);

}
