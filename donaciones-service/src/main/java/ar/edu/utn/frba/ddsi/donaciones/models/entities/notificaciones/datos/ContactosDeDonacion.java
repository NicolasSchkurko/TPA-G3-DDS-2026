package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;

/** Resuelve los medios de contacto de los extremos de una donación sin propagar nulos por los
 * armadores de notificaciones. */
public final class ContactosDeDonacion {

    private ContactosDeDonacion() {
    }

    public static MediosDeContacto donante(Donacion donacion) {
        if (donacion == null || donacion.getDonante() == null || donacion.getDonante().getPersona() == null) {
            return new MediosDeContacto();
        }
        return oVacio(donacion.getDonante().getPersona().getMediosDeContacto());
    }

    public static MediosDeContacto entidad(Donacion donacion) {
        if (donacion == null || donacion.getEntidad() == null || donacion.getEntidad().getPersonaJuridica() == null) {
            return new MediosDeContacto();
        }
        return oVacio(donacion.getEntidad().getPersonaJuridica().getMediosDeContacto());
    }

    private static MediosDeContacto oVacio(MediosDeContacto medios) {
        return medios != null ? medios : new MediosDeContacto();
    }
}
