package ar.edu.utn.frba.ddsi.front.config;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Exige que el chofer acepte los términos antes de entrar a su portal. La aceptación se guarda en un atributo
 * versionado de Keycloak y se cachea en la sesión para no consultar la Admin API en cada request. */
@Component
public class ChoferTerminosInterceptor implements HandlerInterceptor {

    public static final String ATRIBUTO_SESION = "terminosChoferAceptados";
    public static final String RUTA_ACEPTACION = "/chofer/terminos";

    private final KeycloakRegistrationClient keycloakRegistrationClient;

    public ChoferTerminosInterceptor(KeycloakRegistrationClient keycloakRegistrationClient) {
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
        HttpSession session = request.getSession(false);
        if (session != null && Boolean.TRUE.equals(session.getAttribute(ATRIBUTO_SESION))) {
            return true;
        }
        if (tieneAceptacion(authentication)) {
            request.getSession(true).setAttribute(ATRIBUTO_SESION, true);
            return true;
        }
        response.sendRedirect(request.getContextPath() + RUTA_ACEPTACION);
        return false;
    }

    private boolean tieneAceptacion(Authentication authentication) {
        String userId = subDe(authentication);
        return userId != null && keycloakRegistrationClient.terminosAceptados(userId);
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
