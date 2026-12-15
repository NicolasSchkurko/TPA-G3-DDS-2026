package ar.edu.utn.frba.ddsi.front.config;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.terminos.RolTerminos;
import ar.edu.utn.frba.ddsi.front.terminos.TerminosSesion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Exige que cada rol acepte su versión vigente de los términos antes de entrar a las páginas privadas. La
 * aceptación se guarda en atributos versionados de Keycloak (uno por rol) y se cachea en la sesión para no
 * consultar la Admin API en cada request. */
@Component
public class TerminosAceptacionInterceptor implements HandlerInterceptor {

    public static final String RUTA_ACEPTACION = "/aceptar-terminos";
    public static final String ATRIBUTO_DESTINO = "terminosDestino";

    private final KeycloakRegistrationClient keycloakRegistrationClient;

    public TerminosAceptacionInterceptor(KeycloakRegistrationClient keycloakRegistrationClient) {
        this.keycloakRegistrationClient = keycloakRegistrationClient;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (esRutaDeAceptacion(request)) {
            return true;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return true;
        }
        Set<RolTerminos> roles = RolTerminos.desdeAutoridades(authentication.getAuthorities());
        if (roles.isEmpty()) {
            return true;
        }
        HttpSession session = request.getSession(false);
        if (TerminosSesion.aceptados(session, roles)) {
            return true;
        }

        String userId = subDe(authentication);
        if (userId != null) {
            Map<RolTerminos, String> aceptadas = keycloakRegistrationClient.terminosAceptadosPorRol(userId);
            Set<RolTerminos> vigentes = EnumSet.noneOf(RolTerminos.class);
            for (RolTerminos rol : roles) {
                if (rol.getVersionActual().equals(aceptadas.get(rol))) {
                    vigentes.add(rol);
                }
            }
            TerminosSesion.marcar(request.getSession(true), vigentes);
        }

        if (TerminosSesion.aceptados(request.getSession(true), roles)) {
            return true;
        }

        // Guardamos a dónde quería ir para volver después de aceptar (solo en navegaciones GET).
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            String destino = request.getRequestURI();
            if (request.getQueryString() != null && !request.getQueryString().isBlank()) {
                destino += "?" + request.getQueryString();
            }
            request.getSession(true).setAttribute(ATRIBUTO_DESTINO, destino);
        }
        response.sendRedirect(request.getContextPath() + RUTA_ACEPTACION);
        return false;
    }

    private static String subDe(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof OidcUser oidcUser) {
            String sub = oidcUser.getSubject();
            if (sub != null && !sub.isBlank()) {
                return sub.trim();
            }
        }
        return null;
    }

    private static boolean esRutaDeAceptacion(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && uri.endsWith(RUTA_ACEPTACION);
    }
}
