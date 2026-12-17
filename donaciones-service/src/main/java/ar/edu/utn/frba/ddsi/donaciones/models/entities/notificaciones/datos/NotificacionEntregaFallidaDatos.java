package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import java.util.List;

public record NotificacionEntregaFallidaDatos(
        PayloadEntregaDTO datosEntrega,
        MediosDeContacto contactoDonante,
        MediosDeContacto contactoEntidad,
        List<MedioDeContacto> contactosAdmin) implements DatosNotificacion {
}
