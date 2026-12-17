package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;

public record NotificacionDonacionAsignadaDatos(
        Donacion donacion,
        MediosDeContacto contactoDonante,
        MediosDeContacto contactoEntidad) implements DatosNotificacion {
}
