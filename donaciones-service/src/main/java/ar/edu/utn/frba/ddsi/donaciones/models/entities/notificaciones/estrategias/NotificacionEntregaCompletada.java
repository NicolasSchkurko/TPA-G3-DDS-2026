package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import org.springframework.stereotype.Component;

@Component
public class NotificacionEntregaCompletada implements EstrategiaNotificacion<NotificacionEntregaDatos> {

    private final EnvioDeNotificaciones envioDeNotificaciones;

    public NotificacionEntregaCompletada(
            EnvioDeNotificaciones envioDeNotificaciones) {

        this.envioDeNotificaciones = envioDeNotificaciones;
    }

    @Override
    public Class<NotificacionEntregaDatos> getTipoDatos() {
        return NotificacionEntregaDatos.class;
    }

    @Override
    public void ejecutar(NotificacionEntregaDatos evento) {

        Mensaje mensaje = new Mensaje(
                "Donación Entregada Exitosamente",
                "Comprobante de Entrega: "
                        + datosEntregaTexto(evento.datosEntrega()),
                TipoDeMensaje.CAMBIO_ESTADO
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                evento.contactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                evento.contactoEntidad(),
                mensaje
        );

    }

    private String datosEntregaTexto(
            PayloadEntregaDTO datos) {

        return String.format(
                "Fecha entrega: %s. Hora entrega: %s. Patente camión: %s. Conductor a cargo: %s.",
                EstrategiaNotificacion.valorOTexto(datos.getFechaEntrega(), "sin dato"),
                EstrategiaNotificacion.valorOTexto(datos.getHoraEntrega(), "sin dato"),
                EstrategiaNotificacion.valorOTexto(datos.getPatenteCamion(), "sin dato"),
                EstrategiaNotificacion.valorOTexto(datos.getNombreChofer(), "sin dato")
        );
    }

}
