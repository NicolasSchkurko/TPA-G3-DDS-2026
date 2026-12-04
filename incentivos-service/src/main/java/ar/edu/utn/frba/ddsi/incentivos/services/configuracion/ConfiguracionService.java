package ar.edu.utn.frba.ddsi.incentivos.services.configuracion;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.Configuracion.Configuracion;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.SpringRepositories.RepositorioConfiguracion;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Configuracion operativa de incentivos: catalogo de claves permitidas, defaults (tomados
 * del .env/properties al arrancar) y overrides persistidos en la tabla {@code configuracion}.
 */
@Service
public class ConfiguracionService {

    public static final String DESTACADAS_ESTRATEGIA = "incentivos.destacadas.estrategia";
    public static final String DESTACADAS_LIMITE = "incentivos.destacadas.limite";
    public static final String MISIONES_CRON = "incentivos.misiones.cron";
    public static final String RANKINGS_CRON = "incentivos.rankings.cron";
    public static final String OUTBOX_NOTIFICACIONES_INTERVALO = "incentivos.outbox.notificaciones.intervalo-ms";
    public static final String OUTBOX_N8N_INTERVALO = "incentivos.outbox.n8n.intervalo-ms";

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
            @Value("${incentivos.destacadas.estrategia:mision}") String destacadasEstrategia,
            @Value("${incentivos.destacadas.limite:30}") String destacadasLimite,
            @Value("${servicio.notificaciones.outbox.intervalo-reintento-ms:30000}") String outboxNotificaciones,
            @Value("${servicio.n8n.intervalo-reintento-ms:30000}") String outboxN8n) {
        this.repositorio = repositorio;
        this.definiciones = List.of(
                new Definicion(DESTACADAS_ESTRATEGIA,
                        "Criterio de las donaciones destacadas del landing publico.",
                        destacadasEstrategia, "opciones",
                        List.of("mision", "magnitud", "recientes"), false),
                new Definicion(DESTACADAS_LIMITE,
                        "Cantidad maxima de donaciones destacadas (1 a 100).",
                        destacadasLimite, "entero", null, false),
                new Definicion(MISIONES_CRON,
                        "Horario (cron) de la revision diaria de constancia de misiones.",
                        "0 0 0 * * ?", "cron", null, true),
                new Definicion(RANKINGS_CRON,
                        "Horario (cron) del cierre mensual de rankings.",
                        "0 5 0 1 * ?", "cron", null, true),
                new Definicion(OUTBOX_NOTIFICACIONES_INTERVALO,
                        "Intervalo en ms del reintento de notificaciones pendientes (outbox).",
                        outboxNotificaciones, "entero", null, true),
                new Definicion(OUTBOX_N8N_INTERVALO,
                        "Intervalo en ms del reintento de publicaciones a n8n (outbox).",
                        outboxN8n, "entero", null, true));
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
                // Un valor vacio vuelve al default del .env.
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
                if (DESTACADAS_LIMITE.equals(definicion.clave()) && numero > 100) {
                    throw new IllegalArgumentException("El limite de destacadas debe ser entre 1 y 100");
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
