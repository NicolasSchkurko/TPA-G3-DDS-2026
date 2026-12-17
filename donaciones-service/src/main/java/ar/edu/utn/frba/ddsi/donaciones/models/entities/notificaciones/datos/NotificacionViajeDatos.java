package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import lombok.Getter;

@Getter
public class NotificacionViajeDatos extends DatosNotificacion {

    private final String urlRuta;

    public NotificacionViajeDatos(String urlRuta,
                                  MediosDeContacto contactoDonante,
                                  MediosDeContacto contactoEntidad) {
        super(contactoDonante, contactoEntidad);
        this.urlRuta = urlRuta;
    }
}
