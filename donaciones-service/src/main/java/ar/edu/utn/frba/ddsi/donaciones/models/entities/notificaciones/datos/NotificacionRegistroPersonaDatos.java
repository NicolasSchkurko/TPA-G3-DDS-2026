package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;

public record NotificacionRegistroPersonaDatos(
        Donante donante,
        MediosDeContacto contactoDonante) implements DatosNotificacion {
}
