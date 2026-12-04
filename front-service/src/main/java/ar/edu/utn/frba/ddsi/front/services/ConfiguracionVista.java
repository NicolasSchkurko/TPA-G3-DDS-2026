package ar.edu.utn.frba.ddsi.front.services;

import ar.edu.utn.frba.ddsi.front.clients.ConfiguracionApiClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Traduce las claves de configuracion a controles entendibles por un humano:
 * los cron se editan como "diario a las HH:MM" o "mensual el dia D a las HH:MM",
 * y los intervalos en milisegundos como numero + unidad (segundos/minutos).
 * El valor que viaja al backend sigue siendo el original (cron o ms).
 */
public final class ConfiguracionVista {

    public record Item(
            String clave,
            String valor,
            String defecto,
            String descripcion,
            String tipo,
            List<String> opciones,
            boolean requiereReinicio,
            String cronModo,
            String cronHora,
            String cronDia,
            String cronCadaHoras,
            String msValor,
            String msUnidad) {
    }

    private static final Pattern DIARIO = Pattern.compile("^0 (\\d{1,2}) (\\d{1,2}) \\* \\* \\?$");
    private static final Pattern MENSUAL =
            Pattern.compile("^0 (\\d{1,2}) (\\d{1,2}) (\\d{1,2}) \\* \\?$");
    private static final Pattern CADA_HORAS =
            Pattern.compile("^0 0 \\*/(\\d{1,2}) \\* \\* \\?$");

    private ConfiguracionVista() {
    }

    public static Item desde(ConfiguracionApiClient.ItemConfig item) {
        String cronModo = null;
        String cronHora = null;
        String cronDia = null;
        String cronCadaHoras = null;
        String msValor = null;
        String msUnidad = null;

        if ("cron".equals(item.tipo())) {
            Matcher diario = DIARIO.matcher(item.valor());
            Matcher mensual = MENSUAL.matcher(item.valor());
            Matcher cadaHoras = CADA_HORAS.matcher(item.valor());
            if (diario.matches()) {
                cronModo = "diario";
                cronHora = String.format("%02d:%02d", Integer.parseInt(diario.group(2)),
                        Integer.parseInt(diario.group(1)));
            } else if (mensual.matches()) {
                cronModo = "mensual";
                cronHora = String.format("%02d:%02d", Integer.parseInt(mensual.group(2)),
                        Integer.parseInt(mensual.group(1)));
                cronDia = mensual.group(3);
            } else if (cadaHoras.matches()) {
                cronModo = "cada-n-horas";
                cronCadaHoras = cadaHoras.group(1);
            } else {
                cronModo = "avanzado";
            }
        } else if (esIntervaloMs(item)) {
            long milisegundos = parseLong(item.valor(), 0);
            if (milisegundos > 0 && milisegundos % 60000 == 0) {
                msValor = String.valueOf(milisegundos / 60000);
                msUnidad = "minutos";
            } else {
                msValor = milisegundos % 1000 == 0
                        ? String.valueOf(milisegundos / 1000)
                        : String.valueOf(milisegundos / 1000.0);
                msUnidad = "segundos";
            }
        }

        return new Item(item.clave(), item.valor(), item.defecto(), item.descripcion(), item.tipo(),
                item.opciones(), item.requiereReinicio(), cronModo, cronHora, cronDia,
                cronCadaHoras, msValor, msUnidad);
    }

    /**
     * Convierte los campos del formulario al mapa final de claves/valores:
     * filtra el CSRF y los campos auxiliares, recompone cron y milisegundos.
     */
    public static Map<String, String> aplicar(Map<String, String> campos) {
        Map<String, String> valores = new LinkedHashMap<>();
        campos.forEach((clave, valor) -> {
            if (!clave.startsWith("_") && !clave.startsWith("cfg-")) {
                valores.put(clave, valor);
            }
        });

        campos.forEach((clave, valor) -> {
            if (clave.startsWith("cfg-modo-") && valor != null) {
                String base = clave.substring("cfg-modo-".length());
                if ("diario".equals(valor) || "mensual".equals(valor)) {
                    String hora = campos.get("cfg-hora-" + base);
                    String dia = campos.get("cfg-dia-" + base);
                    valores.put(base, componerCron(valor, hora, dia));
                } else if ("cada-n-horas".equals(valor)) {
                    valores.put(base, componerCadaHoras(campos.get("cfg-horas-" + base)));
                }
                // "avanzado": queda el valor crudo que vino en el input de la clave.
            }
            if (clave.startsWith("cfg-base-") && valor != null) {
                String base = clave.substring("cfg-base-".length());
                String unidad = campos.getOrDefault("cfg-unidad-" + base, "segundos");
                long factor = "minutos".equals(unidad) ? 60000 : 1000;
                double numero;
                try {
                    numero = Double.parseDouble(valor.trim().replace(',', '.'));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(base + " debe ser un numero");
                }
                valores.put(base, String.valueOf(Math.round(numero * factor)));
            }
        });

        // Los auxiliares ya se procesaron: no viajan al backend.
        valores.keySet().removeIf(clave -> clave.startsWith("cfg-"));
        return valores;
    }

    static String componerCron(String modo, String hora, String dia) {
        String[] partes = hora == null ? new String[0] : hora.trim().split(":");
        if (partes.length != 2) {
            throw new IllegalArgumentException("Hora invalida: se espera HH:MM");
        }
        int h;
        int m;
        try {
            h = Integer.parseInt(partes[0]);
            m = Integer.parseInt(partes[1]);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Hora invalida: se espera HH:MM");
        }
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            throw new IllegalArgumentException("Hora fuera de rango");
        }
        if ("mensual".equals(modo)) {
            int d;
            try {
                d = Integer.parseInt(dia == null ? "" : dia.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Dia del mes invalido");
            }
            if (d < 1 || d > 28) {
                throw new IllegalArgumentException("El dia del mes debe estar entre 1 y 28");
            }
            return String.format("0 %d %d %d * ?", m, h, d);
        }
        return String.format("0 %d %d * * ?", m, h);
    }

    static String componerCadaHoras(String horas) {
        int n;
        try {
            n = Integer.parseInt(horas == null ? "" : horas.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("La frecuencia en horas debe ser un numero");
        }
        if (n < 1 || n > 23) {
            throw new IllegalArgumentException("La frecuencia debe estar entre 1 y 23 horas");
        }
        return String.format("0 0 */%d * * ?", n);
    }

    private static boolean esIntervaloMs(ConfiguracionApiClient.ItemConfig item) {
        return "entero".equals(item.tipo()) && item.clave() != null
                && item.clave().endsWith("-ms");
    }

    private static long parseLong(String valor, long defecto) {
        try {
            return Long.parseLong(String.valueOf(valor).trim());
        } catch (NumberFormatException e) {
            return defecto;
        }
    }
}
