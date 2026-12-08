package ar.edu.utn.frba.ddsi.donaciones.services.configuracion;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.Configuracion.Configuracion;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.SpringRepositories.RepositorioConfiguracion;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configuracion operativa de donaciones: catalogo de claves permitidas, defaults del
 * .env/properties y overrides persistidos en la tabla {@code configuracion}.
 */
@Service
public class ConfiguracionService {

    public static final String ALGORITMOS = "donaciones.asignacion.algoritmos";
    public static final String ASIGNACION_CRON = "donaciones.asignacion.cron";
    public static final String ACTIVIDAD_CRON = "donaciones.actividad.cron";
    public static final String INACTIVIDAD_DIAS = "donaciones.inactividad.dias";
    public static final String GEOCODING_ENABLED = "donaciones.geocoding.enabled";
    public static final String GEOCODING_CRON = "donaciones.geocoding.cron";
    public static final String GEOCODING_MAX = "donaciones.geocoding.max-por-corrida";
    public static final String OUTBOX_INCENTIVOS_INTERVALO = "donaciones.outbox.incentivos.intervalo-ms";
    public static final String OUTBOX_PUBLICACIONES_INTERVALO = "donaciones.outbox.publicaciones.intervalo-ms";

    public record Definicion(
            String clave,
            String descripcion,
            String defecto,
            String tipo,
            List<String> opciones,
            boolean requiereReinicio) {
    }

    public record Valor(
            String clave,
            String valor,
            String defecto,
            String descripcion,
            String tipo,
            List<String> opciones,
            boolean requiereReinicio) {
    }

    private final RepositorioConfiguracion repositorio;
    private final List<Definicion> definiciones;

    public ConfiguracionService(
            RepositorioConfiguracion repositorio,
            @Value("${geocoding.cron.cron:0 30 0 * * ?}") String geocodingCron,
            @Value("${geocoding.cron.enabled:true}") String geocodingEnabled,
            @Value("${geocoding.cron.max-por-corrida:1000}") String geocodingMax,
            @Value("${servicio.incentivos.outbox.intervalo-reintento-ms:30000}") String outboxIncentivos,
            @Value("${servicio.outbox.publicaciones.intervalo-reintento-ms:30000}") String outboxPublicaciones) {
        this.repositorio = repositorio;
        this.definiciones = List.of(
                new Definicion(ALGORITMOS,
                        "Algoritmos del asignador: ambos, compatibilidad o subatendidos.",
                        "ambos", "opciones",
                        List.of("ambos", "compatibilidad", "subatendidos"), false),
                new Definicion(ASIGNACION_CRON,
                        "Horario (cron) del matchmaking automatico de donaciones.",
                        "0 0 */2 * * ?", "cron", null, true),
                new Definicion(ACTIVIDAD_CRON,
                        "Horario (cron) de la revision diaria de actividad de donantes.",
                        "0 0 0 * * ?", "cron", null, true),
                new Definicion(INACTIVIDAD_DIAS,
                        "Dias sin donar tras los que se avisa al donante inactivo.",
                        "20", "entero", null, false),
                new Definicion(GEOCODING_ENABLED,
                        "Activa el backfill nocturno de coordenadas (Georef).",
                        geocodingEnabled, "booleano", null, false),
                new Definicion(GEOCODING_CRON,
                        "Horario (cron) del backfill de coordenadas.",
                        geocodingCron, "cron", null, true),
                new Definicion(GEOCODING_MAX,
                        "Maximo de direcciones geocodificadas por corrida.",
                        geocodingMax, "entero", null, false),
                new Definicion(OUTBOX_INCENTIVOS_INTERVALO,
                        "Intervalo en ms del reintento de eventos hacia incentivos (outbox).",
                        outboxIncentivos, "entero", null, true),
                new Definicion(OUTBOX_PUBLICACIONES_INTERVALO,
                        "Intervalo en ms del reintento de publicaciones a Rabbit (logística y notificaciones).",
                        outboxPublicaciones, "entero", null, true));
    }

    public List<Valor> listar() {
        return definiciones.stream()
                .map(def -> new Valor(def.clave(), obtener(def.clave(), def.defecto()),
                        def.defecto(), def.descripcion(), def.tipo(), def.opciones(),
                        def.requiereReinicio()))
                .toList();
    }

    public String obtener(String clave, String defecto) {
        return repositorio.findById(clave)
                .map(Configuracion::getValor)
                .filter(valor -> valor != null && !valor.isBlank())
                .orElse(defecto);
    }

    public int entero(String clave, int defecto) {
        try {
            return Integer.parseInt(obtener(clave, String.valueOf(defecto)).trim());
        } catch (NumberFormatException e) {
            return defecto;
        }
    }

    public boolean booleano(String clave, boolean defecto) {
        return Boolean.parseBoolean(obtener(clave, String.valueOf(defecto)).trim());
    }

    @Transactional
    public void guardar(Map<String, String> valores) {
        valores.forEach((clave, valor) -> {
            Definicion definicion = definiciones.stream()
                    .filter(def -> def.clave().equals(clave))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Clave de configuracion desconocida: " + clave));

            if (valor == null || valor.isBlank()) {
                repositorio.deleteById(clave);
                return;
            }

            validar(definicion, valor.trim());
            Configuracion configuracion = repositorio.findById(clave).orElseGet(Configuracion::new);
            configuracion.setClave(clave);
            configuracion.setValor(valor.trim());
            configuracion.setActualizadoEn(LocalDateTime.now());
            repositorio.save(configuracion);
        });
    }

    private void validar(Definicion definicion, String valor) {
        switch (definicion.tipo()) {
            case "opciones" -> {
                if (!definicion.opciones().contains(valor)) {
                    throw new IllegalArgumentException("Valor invalido para " + definicion.clave()
                            + ". Opciones: " + String.join(", ", definicion.opciones()));
                }
            }
            case "entero" -> {
                int numero;
                try {
                    numero = Integer.parseInt(valor);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(definicion.clave() + " debe ser un numero entero");
                }
                if (numero <= 0) {
                    throw new IllegalArgumentException(definicion.clave() + " debe ser mayor a cero");
                }
            }
            case "booleano" -> {
                if (!valor.equalsIgnoreCase("true") && !valor.equalsIgnoreCase("false")) {
                    throw new IllegalArgumentException(definicion.clave() + " debe ser true o false");
                }
            }
            case "cron" -> {
                if (!CronExpression.isValidExpression(valor)) {
                    throw new IllegalArgumentException("Cron invalido para " + definicion.clave());
                }
            }
            default -> {
                // texto libre
            }
        }
    }
}
