package ar.edu.utn.frba.ddsi.logisticas.services.configuracion;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.configuracion.Configuracion;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioConfiguracion;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

/**
 * Configuracion operativa de logistica: deposito, horario de planificacion y reintentos del
 * listener. Defaults del .env/properties + overrides persistidos en Mongo.
 */
@Service
public class ConfiguracionService {

    public static final String DEPOSITO_LATITUD = "logistica.deposito.latitud";
    public static final String DEPOSITO_LONGITUD = "logistica.deposito.longitud";
    public static final String DEPOSITO_ETIQUETA = "logistica.deposito.etiqueta";
    public static final String RUTAS_CRON = "logistica.rutas.cron";
    public static final String REINTENTOS = "logistica.reintentos";
    public static final String ESPERA_REINTENTO_MS = "logistica.espera-reintento-ms";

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
            @Value("${logistica.deposito.latitud:-34.5986317}") String depositoLatitud,
            @Value("${logistica.deposito.longitud:-58.4226973}") String depositoLongitud,
            @Value("${logistica.deposito.etiqueta:Depósito}") String depositoEtiqueta,
            @Value("${logistica.reintentos:3}") String reintentos,
            @Value("${logistica.espera-reintento-ms:2000}") String esperaReintento) {
        this.repositorio = repositorio;
        this.definiciones = List.of(
                new Definicion(DEPOSITO_LATITUD,
                        "Latitud del deposito central (origen de las rutas).",
                        depositoLatitud, "decimal", null, false),
                new Definicion(DEPOSITO_LONGITUD,
                        "Longitud del deposito central (origen de las rutas).",
                        depositoLongitud, "decimal", null, false),
                new Definicion(DEPOSITO_ETIQUETA,
                        "Nombre visible del deposito en mapas y seguimiento.",
                        depositoEtiqueta, "texto", null, false),
                new Definicion(RUTAS_CRON,
                        "Horario (cron) de la planificacion automatica de rutas.",
                        "0 0 2 * * ?", "cron", null, true),
                new Definicion(REINTENTOS,
                        "Intentos del listener de donaciones antes de mandar a la DLQ.",
                        reintentos, "entero", null, false),
                new Definicion(ESPERA_REINTENTO_MS,
                        "Espera en ms entre reintentos del listener de donaciones.",
                        esperaReintento, "entero", null, false));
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

    public double decimal(String clave, double defecto) {
        try {
            return Double.parseDouble(obtener(clave, String.valueOf(defecto)).trim());
        } catch (NumberFormatException e) {
            return defecto;
        }
    }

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
            configuracion.setActualizadoEn(Instant.now());
            repositorio.save(configuracion);
        });
    }

    private void validar(Definicion definicion, String valor) {
        switch (definicion.tipo()) {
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
            case "decimal" -> {
                double numero;
                try {
                    numero = Double.parseDouble(valor);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(definicion.clave() + " debe ser un numero");
                }
                if (DEPOSITO_LATITUD.equals(definicion.clave()) && (numero < -90 || numero > 90)) {
                    throw new IllegalArgumentException("La latitud debe estar entre -90 y 90");
                }
                if (DEPOSITO_LONGITUD.equals(definicion.clave()) && (numero < -180 || numero > 180)) {
                    throw new IllegalArgumentException("La longitud debe estar entre -180 y 180");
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
