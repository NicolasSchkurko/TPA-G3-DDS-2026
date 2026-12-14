package ar.edu.utn.frba.ddsi.front.terminos;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;

/** Roles de la aplicación con condiciones de uso propias. Cada rol tiene su versión vigente y sus atributos en
 * Keycloak, así se puede subir la versión de un rol sin obligar a los demás a aceptar de nuevo. */
public enum RolTerminos {
    DONANTE("Donante", "v1"),
    ENTIDAD("Entidad", "v1"),
    CHOFER("Chofer", "v1"),
    ADMIN("Administrador", "v1");

    private final String etiqueta;
    private final String versionActual;

    RolTerminos(String etiqueta, String versionActual) {
        this.etiqueta = etiqueta;
        this.versionActual = versionActual;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /** Versión de términos que el rol debe tener aceptada. Para exigir una nueva aceptación alcanza con cambiarla
     * acá: los usuarios con la versión anterior vuelven a pasar por la pantalla. */
    public String getVersionActual() {
        return versionActual;
    }

    /** Atributo de Keycloak que guarda la versión aceptada por este rol. */
    public String getAtributoAceptado() {
        return "terminosAceptados" + sufijoAtributo();
    }

    /** Atributo de Keycloak que guarda la fecha ISO-8601 de la aceptación de este rol. */
    public String getAtributoFecha() {
        return "terminosAceptadosEn" + sufijoAtributo();
    }

    private String sufijoAtributo() {
        return switch (this) {
            case DONANTE -> "Donante";
            case ENTIDAD -> "Entidad";
            case CHOFER -> "Chofer";
            case ADMIN -> "Admin";
        };
    }

    /** Resuelve un rol de la aplicación (DONANTE, ENTIDAD, CHOFER, ADMIN). */
    public static Optional<RolTerminos> desdeRol(String rol) {
        if (rol == null || rol.isBlank()) {
            return Optional.empty();
        }
        String normalizado = rol.trim().toUpperCase();
        for (RolTerminos valor : values()) {
            if (valor.name().equals(normalizado)) {
                return Optional.of(valor);
            }
        }
        return Optional.empty();
    }

    /** Roles con términos que tiene la sesión autenticada, a partir de las autoridades ROLE_*. */
    public static Set<RolTerminos> desdeAutoridades(Collection<? extends GrantedAuthority> autoridades) {
        Set<RolTerminos> roles = EnumSet.noneOf(RolTerminos.class);
        if (autoridades == null) {
            return roles;
        }
        for (GrantedAuthority autoridad : autoridades) {
            if (autoridad == null || autoridad.getAuthority() == null) {
                continue;
            }
            String nombre = autoridad.getAuthority();
            if (!nombre.startsWith("ROLE_")) {
                continue;
            }
            desdeRol(nombre.substring("ROLE_".length())).ifPresent(roles::add);
        }
        return roles;
    }
}
