package ar.edu.utn.frba.ddsi.front.utils;

import java.util.Locale;

/** Humaniza estados que llegan como enum del backend (EN_CURSO -> "En curso"). */
public final class Etiquetas {

    private Etiquetas() {
    }

    /**
     * Convierte un valor tipo enum en texto legible: reemplaza guiones bajos por espacios y
     * deja solo la primera letra en mayúscula. Si viene vacío devuelve "Sin estado".
     */
    public static String humanizar(String valor) {
        if (valor == null || valor.isBlank()) {
            return "Sin estado";
        }
        String limpio = valor.trim().replace('_', ' ').toLowerCase(Locale.ROOT);
        return limpio.substring(0, 1).toUpperCase(Locale.ROOT) + limpio.substring(1);
    }
}
