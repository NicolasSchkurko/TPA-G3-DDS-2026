package ar.edu.utn.frba.ddsi.notificaciones.config;

import org.slf4j.MDC;

/**
 * Contexto de negocio para los logs. Agrega pares clave=valor al MDC y los limpia al cerrar,
 * para que todas las lineas de la operacion lleven los mismos tags.
 *
 * <pre>
 * try (LogCtx ctx = LogCtx.de("donacion", id, "entidad", entidadId)) {
 *     ...
 * }
 * </pre>
 */
public final class LogCtx implements AutoCloseable {

    private static final String CLAVE = "ctx";

    private final String previo;

    private LogCtx(String previo) {
        this.previo = previo;
    }

    public static LogCtx de(Object... pares) {
        String previo = MDC.get(CLAVE);
        StringBuilder sb = new StringBuilder(previo == null ? "" : previo);
        for (int i = 0; i + 1 < pares.length; i += 2) {
            Object clave = pares[i];
            Object valor = pares[i + 1];
            if (clave == null || valor == null) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(clave).append('=').append(valor);
        }
        MDC.put(CLAVE, sb.toString());
        return new LogCtx(previo);
    }

    @Override
    public void close() {
        if (previo == null) {
            MDC.remove(CLAVE);
        } else {
            MDC.put(CLAVE, previo);
        }
    }
}
