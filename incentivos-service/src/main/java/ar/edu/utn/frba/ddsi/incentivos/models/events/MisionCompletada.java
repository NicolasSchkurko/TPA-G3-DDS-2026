package ar.edu.utn.frba.ddsi.incentivos.models.events;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.Actividad.ImpactoDonacion;
import java.util.UUID;

/** Se publica cuando un donante termina una misión y recibe su insignia. Lo consumen N8nClient y
 * NotificacionClient. Lleva idUsuario y no el contacto: el listener lo resuelve en AFTER_COMMIT. */
public record MisionCompletada(String misionAnterior,
                               String insigniaObtenida,
                               UUID idInsignia,
                               UUID idUsuario,
                               String nombreUsuario,
                               ImpactoDonacion impactoDonacion) {
    public MisionCompletada(String misionAnterior, String insigniaObtenida,
                            UUID idUsuario, String nombreUsuario,
                            ImpactoDonacion impactoDonacion) {
        this(misionAnterior, insigniaObtenida, null, idUsuario, nombreUsuario, impactoDonacion);
    }
}
