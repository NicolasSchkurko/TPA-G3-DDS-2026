package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import lombok.Getter;

@Getter
public class NotificacionDonacionAsignadaDatos extends DatosNotificacion {

    private final Donacion donacion;

    public NotificacionDonacionAsignadaDatos(Donacion donacion,
                                             MediosDeContacto contactoDonante,
                                             MediosDeContacto contactoEntidad) {
        super(contactoDonante, contactoEntidad);
        this.donacion = donacion;
    }
}
