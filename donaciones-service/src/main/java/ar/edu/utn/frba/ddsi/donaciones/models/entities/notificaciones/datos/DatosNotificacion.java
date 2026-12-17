package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import lombok.Getter;

/** Base común de los datos que consumen las estrategias de notificación. */
@Getter
public abstract class DatosNotificacion {

    private final MediosDeContacto contactoDonante;
    private final MediosDeContacto contactoEntidad;

    protected DatosNotificacion(MediosDeContacto contactoDonante,
                                MediosDeContacto contactoEntidad) {
        this.contactoDonante = contactoDonante;
        this.contactoEntidad = contactoEntidad;
    }
}
