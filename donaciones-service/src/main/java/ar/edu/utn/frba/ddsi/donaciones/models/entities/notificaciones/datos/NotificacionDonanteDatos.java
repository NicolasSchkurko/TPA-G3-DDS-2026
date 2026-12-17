package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import lombok.Getter;

@Getter
public class NotificacionDonanteDatos extends DatosNotificacion {

    private final Donante donante;

    public NotificacionDonanteDatos(Donante donante,
                                    MediosDeContacto contactoDonante,
                                    MediosDeContacto contactoEntidad) {
        super(contactoDonante, contactoEntidad);
        this.donante = donante;
    }
}
