package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;

public record NotificacionEntregaDatos(
        PayloadEntregaDTO datosEntrega,
        MediosDeContacto contactoDonante,
        MediosDeContacto contactoEntidad) implements DatosNotificacion {
}
