package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import lombok.Getter;

@Getter
public class NotificacionEntregaDatos extends DatosNotificacion {

    private final PayloadEntregaDTO datosEntrega;

    public NotificacionEntregaDatos(PayloadEntregaDTO datosEntrega,
                                    MediosDeContacto contactoDonante,
                                    MediosDeContacto contactoEntidad) {
        super(contactoDonante, contactoEntidad);
        this.datosEntrega = datosEntrega;
    }
}
