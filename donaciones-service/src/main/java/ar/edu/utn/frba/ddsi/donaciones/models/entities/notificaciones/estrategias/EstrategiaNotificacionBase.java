package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.DatosNotificacion;

/** Base común a las estrategias de notificación: concentra el envío y los helpers compartidos. */

public abstract class EstrategiaNotificacionBase<T extends DatosNotificacion> implements EstrategiaNotificacion<T> {

    protected final EnvioDeNotificaciones envioDeNotificaciones;

    protected EstrategiaNotificacionBase(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    protected String valorOTexto(
            String valor,
            String textoPorDefecto) {

        if (valor == null || valor.isBlank()) {
            return textoPorDefecto;
        }

        return valor;
    }

}
