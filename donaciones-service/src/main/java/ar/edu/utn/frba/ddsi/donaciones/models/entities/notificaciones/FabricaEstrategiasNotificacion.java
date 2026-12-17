package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.DatosNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.EstrategiaNotificacion;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Provee la estrategia de notificación correspondiente a un tipo de datos. Actúa como punto
 * central de acceso a las estrategias registradas, keyeadas por la clase del registro de datos
 * (un evento, un tipo de datos). */
@Component
public class FabricaEstrategiasNotificacion {

    private final Map<Class<?>, EstrategiaNotificacion<?>> estrategias;

    public FabricaEstrategiasNotificacion(
            List<EstrategiaNotificacion<?>> estrategiasRegistradas) {

        Map<Class<?>, EstrategiaNotificacion<?>> porTipo = new HashMap<>();
        for (EstrategiaNotificacion<?> estrategia : estrategiasRegistradas) {
            EstrategiaNotificacion<?> anterior = porTipo.put(estrategia.getTipoDatos(), estrategia);
            if (anterior != null) {
                throw new IllegalStateException("Hay más de una EstrategiaNotificacion registrada para "
                        + estrategia.getTipoDatos().getSimpleName());
            }
        }

        // Fail-fast: si a un evento le falta su estrategia (o su @Component), mejor romper al
        // arrancar que la primera vez que se dispare en producción.
        for (Class<?> tipoDatos : DatosNotificacion.class.getPermittedSubclasses()) {
            if (!porTipo.containsKey(tipoDatos)) {
                throw new IllegalStateException("No hay una EstrategiaNotificacion registrada como bean para "
                        + tipoDatos.getSimpleName());
            }
        }
        this.estrategias = Map.copyOf(porTipo);
    }

    public void ejecutar(DatosNotificacion datos) {
        if (datos == null) {
            throw new IllegalArgumentException("Los datos de la notificación no pueden ser nulos");
        }
        EstrategiaNotificacion<?> estrategia = estrategias.get(datos.getClass());
        if (estrategia == null) {
            throw new IllegalArgumentException(
                    "No existe una estrategia para " + datos.getClass().getSimpleName());
        }
        ejecutarConEstrategia(estrategia, datos);
    }

    @SuppressWarnings("unchecked")
    private void ejecutarConEstrategia(EstrategiaNotificacion<?> estrategia, DatosNotificacion datos) {
        // La estrategia está keyeada por getTipoDatos(), que coincide con datos.getClass().
        ((EstrategiaNotificacion<DatosNotificacion>) estrategia).ejecutar(datos);
    }
}
