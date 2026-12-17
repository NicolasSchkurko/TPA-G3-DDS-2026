package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import java.util.List;
import lombok.Getter;

@Getter
public class NotificacionEntregaFallidaDatos extends DatosNotificacion {

    private final PayloadEntregaDTO datosEntrega;
    private final List<MedioDeContacto> contactosAdmin;

    public NotificacionEntregaFallidaDatos(PayloadEntregaDTO datosEntrega,
                                           MediosDeContacto contactoDonante,
                                           MediosDeContacto contactoEntidad,
                                           List<MedioDeContacto> contactosAdmin) {
        super(contactoDonante, contactoEntidad);
        this.datosEntrega = datosEntrega;
        this.contactosAdmin = contactosAdmin;
    }
}
