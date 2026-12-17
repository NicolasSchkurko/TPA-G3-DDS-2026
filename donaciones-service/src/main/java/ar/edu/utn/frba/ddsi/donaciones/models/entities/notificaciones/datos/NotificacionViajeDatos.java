package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;

public record NotificacionViajeDatos(
        String urlRuta,
        MediosDeContacto contactoDonante,
        MediosDeContacto contactoEntidad) implements DatosNotificacion {
}
