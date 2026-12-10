package ar.edu.utn.frba.ddsi.donaciones.models.scheduler;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.direccion.Direccion;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorGeoref;
import ar.edu.utn.frba.ddsi.donaciones.services.configuracion.ConfiguracionService;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Backfill nocturno de coordenadas. No reemplaza el geocoding del alta: solo reintenta lo que quedó nulo
 * porque Georef estaba caído o no encontró la dirección en ese momento. */
@Component
public class GeocodingScheduler {

    private static final Logger log = LoggerFactory.getLogger(GeocodingScheduler.class);

    /** Tope de filas leídas por iteración; el gestor igual parte en lotes de 1000. */
    private static final int TAMANO_LOTE = GestorGeoref.TAMANO_LOTE;

    private final GestorGeoref gestorGeoref;
    private final boolean habilitado;
    private final int maxPorCorrida;
    private final int reintentoDias;
    private final int intentosMaximos;
    private ConfiguracionService configuracion;

    public GeocodingScheduler(
            GestorGeoref gestorGeoref,
            @Value("${geocoding.cron.enabled:true}") boolean habilitado,
            @Value("${geocoding.cron.max-por-corrida:1000}") int maxPorCorrida,
            @Value("${geocoding.cron.reintento-dias:7}") int reintentoDias,
            @Value("${geocoding.cron.intentos-maximos:3}") int intentosMaximos) {
        this.gestorGeoref = gestorGeoref;
        this.habilitado = habilitado;
        this.maxPorCorrida = maxPorCorrida;
        this.reintentoDias = reintentoDias;
        this.intentosMaximos = intentosMaximos;
    }

    @Autowired
    public GeocodingScheduler(
            GestorGeoref gestorGeoref,
            ConfiguracionService configuracion,
            @Value("${geocoding.cron.enabled:true}") boolean habilitado,
            @Value("${geocoding.cron.max-por-corrida:1000}") int maxPorCorrida,
            @Value("${geocoding.cron.reintento-dias:7}") int reintentoDias,
            @Value("${geocoding.cron.intentos-maximos:3}") int intentosMaximos) {
        this(gestorGeoref, habilitado, maxPorCorrida, reintentoDias, intentosMaximos);
        this.configuracion = configuracion;
    }

    public void geocodificarPendientes() {
        boolean habilitado = configuracion != null
                ? configuracion.booleano(ConfiguracionService.GEOCODING_ENABLED, this.habilitado)
                : this.habilitado;
        int maxPorCorrida = configuracion != null
                ? configuracion.entero(ConfiguracionService.GEOCODING_MAX, this.maxPorCorrida)
                : this.maxPorCorrida;

        if (!habilitado || !gestorGeoref.isEnabled() || maxPorCorrida <= 0) {
            return;
        }

        LocalDateTime limite = LocalDateTime.now().minusDays(reintentoDias);
        int restantes = maxPorCorrida;
        int procesadas = 0;

        // 1) Entidades primero: son domicilios públicos y pueden usar el respaldo de Nominatim.
        while (restantes > 0) {
            int tamano = Math.min(TAMANO_LOTE, restantes);
            List<Direccion> lote = gestorGeoref.buscarPendientesDeEntidades(limite, intentosMaximos, tamano);

            if (lote.isEmpty()) {
                break;
            }

            boolean georefOk = gestorGeoref.completarCoordenadasConRespaldo(lote);
            gestorGeoref.guardarResultados(lote, georefOk);
            procesadas += lote.size();
            restantes -= lote.size();

            if (!georefOk) {
                log.warn("Cron de geocoding interrumpido por fallo de Georef tras {} direcciones",
                        procesadas);
                return;
            }
        }

        // 2) Resto (donantes): solo Georef, nunca se envían domicilios personales a Nominatim.
        while (restantes > 0) {
            int tamano = Math.min(TAMANO_LOTE, restantes);
            List<Direccion> lote = gestorGeoref.buscarPendientes(limite, intentosMaximos, tamano);

            if (lote.isEmpty()) {
                break;
            }

            // Si Georef falla, se guardan igual las coordenadas parciales que sí se resolvieron
            // antes del corte; las nulas no se marcan como intentadas y se reintentan mañana.
            boolean georefOk = gestorGeoref.completarCoordenadas(lote);
            gestorGeoref.guardarResultados(lote, georefOk);
            procesadas += lote.size();
            restantes -= lote.size();

            if (!georefOk) {
                log.warn("Cron de geocoding interrumpido por fallo de Georef tras {} direcciones",
                        procesadas);
                return;
            }
        }

        if (procesadas > 0) {
            log.info("Cron de geocoding procesó {} direcciones pendientes", procesadas);
        }
    }
}
