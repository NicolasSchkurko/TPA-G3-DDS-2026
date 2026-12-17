package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.DatosNotificacion;

/** Estrategia de notificación (patrón Strategy): cada implementación encapsula la
 *  construcción del mensaje, los destinatarios y el envío por EnvioDeNotificaciones.
 *  {@code T} es el registro de datos que espera {@link #ejecutar(DatosNotificacion)} y su
 *  clase es la clave con la que la fábrica la selecciona. */
public interface EstrategiaNotificacion<T extends DatosNotificacion> {

    Class<T> getTipoDatos();

    void ejecutar(T datos);

    static String valorOTexto(String valor, String textoPorDefecto) {
        return (valor == null || valor.isBlank()) ? textoPorDefecto : valor;
    }
}
