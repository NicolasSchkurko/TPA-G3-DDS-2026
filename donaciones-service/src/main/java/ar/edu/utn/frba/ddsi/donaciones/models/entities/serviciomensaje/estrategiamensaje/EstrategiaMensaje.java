package ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.estrategiamensaje;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.serviciomensaje.EstrategiaNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.servicionotificaciones.ServicioNotificaciones;

/**
 * Una estrategia de mensaje base en caso de que se tenga que repetir logica
 */

public abstract class EstrategiaMensaje implements EstrategiaNotificacion {

    protected final ServicioNotificaciones servicioNotificaciones;

    protected EstrategiaMensaje(
            ServicioNotificaciones servicioNotificaciones) {

        this.servicioNotificaciones = servicioNotificaciones;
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
