package ar.edu.utn.frba.ddsi.front.terminos;

import jakarta.servlet.http.HttpSession;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Caché de la aceptación de términos en la sesión: guarda, por rol, la versión aceptada. Si la versión vigente
 * de un rol cambia, la comparación falla y se vuelve a pedir. */
public final class TerminosSesion {

    public static final String ATRIBUTO = "terminosAceptadosSesion";

    private TerminosSesion() {
    }

    public static boolean aceptado(HttpSession sesion, RolTerminos rol) {
        if (sesion == null || rol == null) {
            return false;
        }
        return rol.getVersionActual().equals(versiones(sesion).get(rol.name()));
    }

    public static boolean aceptados(HttpSession sesion, Collection<RolTerminos> roles) {
        if (roles == null || roles.isEmpty()) {
            return true;
        }
        Map<String, String> versiones = versiones(sesion);
        for (RolTerminos rol : roles) {
            if (rol == null || !rol.getVersionActual().equals(versiones.get(rol.name()))) {
                return false;
            }
        }
        return true;
    }

    public static void marcar(HttpSession sesion, RolTerminos rol) {
        if (sesion == null || rol == null) {
            return;
        }
        Map<String, String> versiones = versiones(sesion);
        versiones.put(rol.name(), rol.getVersionActual());
        sesion.setAttribute(ATRIBUTO, versiones);
    }

    public static void marcar(HttpSession sesion, Collection<RolTerminos> roles) {
        if (sesion == null || roles == null || roles.isEmpty()) {
            return;
        }
        Map<String, String> versiones = versiones(sesion);
        for (RolTerminos rol : roles) {
            if (rol != null) {
                versiones.put(rol.name(), rol.getVersionActual());
            }
        }
        sesion.setAttribute(ATRIBUTO, versiones);
    }

    /** Copia de las versiones aceptadas en esta sesión, por nombre de rol. */
    public static Map<String, String> versiones(HttpSession sesion) {
        Map<String, String> resultado = new HashMap<>();
        if (sesion == null) {
            return resultado;
        }
        Object valor = sesion.getAttribute(ATRIBUTO);
        if (valor instanceof Map<?, ?> mapa) {
            for (Map.Entry<?, ?> entrada : mapa.entrySet()) {
                if (entrada.getKey() != null && entrada.getValue() != null) {
                    resultado.put(entrada.getKey().toString(), entrada.getValue().toString());
                }
            }
        }
        return resultado;
    }
}
