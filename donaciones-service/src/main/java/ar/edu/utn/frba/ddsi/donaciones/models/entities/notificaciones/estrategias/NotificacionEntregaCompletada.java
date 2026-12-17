package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.Mensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import org.springframework.stereotype.Component;

@Component
public class NotificacionEntregaCompletada extends EstrategiaNotificacionBase<NotificacionEntregaDatos> {

    public NotificacionEntregaCompletada(
            EnvioDeNotificaciones envioDeNotificaciones) {

        super(envioDeNotificaciones);
    }

    @Override
    public TipoEventoNotificacion getTipoEvento() {
        return TipoEventoNotificacion.COMPROBANTE_ENTREGA;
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
                        + datosEntregaTexto(evento.getDatosEntrega()),
                TipoDeMensaje.CAMBIO_ESTADO
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                evento.getContactoDonante(),
                mensaje
        );

        envioDeNotificaciones.enviarNotificacionAMediosDeContacto(
                evento.getContactoEntidad(),
                mensaje
        );

    }

    private String datosEntregaTexto(
            PayloadEntregaDTO datos) {

        return String.format(
                "Fecha entrega: %s. Hora entrega: %s. Patente camión: %s. Conductor a cargo: %s.",
                valorOTexto(datos.getFechaEntrega(), "sin dato"),
                valorOTexto(datos.getHoraEntrega(), "sin dato"),
                valorOTexto(datos.getPatenteCamion(), "sin dato"),
                valorOTexto(datos.getNombreChofer(), "sin dato")
        );
    }

}
