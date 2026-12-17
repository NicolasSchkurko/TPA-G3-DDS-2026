package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.DatosNotificacion;

/** Estrategia de notificación (patrón Strategy): cada implementación encapsula la
 *  construcción del mensaje, los destinatarios y el envío por EnvioDeNotificaciones.
 *  {@code T} es el tipo de datos que espera {@link #ejecutar(DatosNotificacion)}. */

public interface EstrategiaNotificacion<T extends DatosNotificacion> {

    TipoEventoNotificacion getTipoEvento();

    Class<T> getTipoDatos();

    void ejecutar(T datos);

}
