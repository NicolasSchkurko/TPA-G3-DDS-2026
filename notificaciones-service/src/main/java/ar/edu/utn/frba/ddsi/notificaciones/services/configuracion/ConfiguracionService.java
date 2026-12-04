package ar.edu.utn.frba.ddsi.notificaciones.services.configuracion;

import ar.edu.utn.frba.ddsi.notificaciones.models.entities.Configuracion.Configuracion;
import ar.edu.utn.frba.ddsi.notificaciones.models.repositories.SpringRepositories.RepositorioConfiguracion;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configuracion operativa de notificaciones: catalogo de claves permitidas, defaults del
 * .env/properties y overrides persistidos en la tabla {@code configuracion}.
 */
@Service
public class ConfiguracionService {

    public static final String ALERTAS_EMAILS = "alertas.emails";
    public static final String REINTENTO_INTERVALO = "notificaciones.reintento.intervalo-ms";
    public static final String REINTENTO_ANTIGUEDAD = "notificaciones.reintento.antiguedad-minutos";
    public static final String REINTENTO_MAX_INTENTOS = "notificaciones.reintento.max-intentos";
    public static final String REINTENTO_ENVIO_COLGADO = "notificaciones.reintento.envio-colgado-minutos";

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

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
            @Value("${alertas.emails:}") String alertasEmails,
            @Value("${notificaciones.reintento.intervalo-ms:300000}") String reintentoIntervalo,
            @Value("${notificaciones.reintento.antiguedad-minutos:10}") String reintentoAntiguedad,
            @Value("${notificaciones.reintento.max-intentos:3}") String reintentoMaxIntentos,
            @Value("${notificaciones.reintento.envio-colgado-minutos:2}") String reintentoEnvioColgado) {
        this.repositorio = repositorio;
        this.definiciones = List.of(
                new Definicion(ALERTAS_EMAILS,
                        "Mails que reciben las alertas de Alertmanager (separados por coma).",
                        alertasEmails, "emails", null, false),
                new Definicion(REINTENTO_INTERVALO,
                        "Intervalo en ms del reintento de notificaciones PENDIENTES.",
                        reintentoIntervalo, "entero", null, true),
                new Definicion(REINTENTO_ANTIGUEDAD,
                        "Antiguedad minima (minutos) para reintentar una PENDIENTE.",
                        reintentoAntiguedad, "entero", null, false),
                new Definicion(REINTENTO_MAX_INTENTOS,
                        "Maximo de republicaciones por notificacion.",
                        reintentoMaxIntentos, "entero", null, false),
                new Definicion(REINTENTO_ENVIO_COLGADO,
                        "Minutos tras los que un envio ENVIANDO se considera colgado y se libera.",
                        reintentoEnvioColgado, "entero", null, false));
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
            case "emails" -> {
                for (String email : valor.split(",")) {
                    if (!email.isBlank() && !EMAIL.matcher(email.trim()).matches()) {
                        throw new IllegalArgumentException("Mail invalido: " + email.trim());
                    }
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
            default -> {
                // texto libre
            }
        }
    }
}
