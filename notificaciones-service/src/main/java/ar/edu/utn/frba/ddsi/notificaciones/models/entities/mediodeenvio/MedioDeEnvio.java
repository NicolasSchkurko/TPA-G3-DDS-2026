package ar.edu.utn.frba.ddsi.notificaciones.models.entities.mediodeenvio;

import ar.edu.utn.frba.ddsi.notificaciones.gateways.NotificacionGateway;
import ar.edu.utn.frba.ddsi.notificaciones.models.entities.notificacion.Notificacion;

public abstract class MedioDeEnvio {

    protected NotificacionGateway gateway;

    public MedioDeEnvio(NotificacionGateway gateway) {
        this.gateway = gateway;
    }



    public abstract void enviarNotificacion(Notificacion notificacion);
}
