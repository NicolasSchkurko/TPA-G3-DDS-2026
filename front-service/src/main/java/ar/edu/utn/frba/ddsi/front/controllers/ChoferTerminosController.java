package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.config.ChoferTerminosInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Primer ingreso del chofer: la aceptación de términos queda registrada en Keycloak antes de dar acceso al
 * portal de rutas. */
@Controller
@RequestMapping(ChoferTerminosInterceptor.RUTA_ACEPTACION)
public class ChoferTerminosController {

    private static final Logger log = LoggerFactory.getLogger(ChoferTerminosController.class);
    private static final String AUTORIDAD = "ROLE_" + KeycloakRegistrationClient.ROL_TERMINOS_ACEPTADOS;
    private static final String ERROR_ACEPTACION =
            "Tenés que aceptar los términos y condiciones para usar el portal de choferes.";

    private final KeycloakRegistrationClient keycloakRegistrationClient;

    public ChoferTerminosController(KeycloakRegistrationClient keycloakRegistrationClient) {
        this.keycloakRegistrationClient = keycloakRegistrationClient;
    }

    @GetMapping
    public String formulario(Authentication authentication, HttpSession session) {
        if (tieneAceptacion(authentication)
                || Boolean.TRUE.equals(session.getAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION))) {
            return "redirect:/chofer";
        }
        return "chofer/terminos";
    }

    @PostMapping
    public String aceptar(@RequestParam(name = "aceptaTerminos", required = false) String aceptaTerminos,
                          Authentication authentication,
                          HttpServletRequest request,
                          Model model,
                          RedirectAttributes redirect) {
        if (!"true".equalsIgnoreCase(aceptaTerminos)) {
            model.addAttribute("error", ERROR_ACEPTACION);
            return "chofer/terminos";
        }
        String userId = subDe(authentication);
        if (userId == null) {
            log.warn("No se pudo identificar la cuenta de Keycloak del chofer para registrar la aceptación.");
            model.addAttribute("error", "No pudimos identificar tu cuenta. Cerrá sesión e ingresá nuevamente.");
            return "chofer/terminos";
        }
        try {
            keycloakRegistrationClient.marcarTerminosAceptados(userId);
        } catch (RuntimeException e) {
            log.error("No se pudo registrar la aceptación de términos del chofer {}: {}",
                    userId, e.getMessage());
            model.addAttribute("error",
                    "No pudimos registrar la aceptación. Intentá nuevamente o contactá a administración.");
            return "chofer/terminos";
        }
        request.getSession(true).setAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION, true);
        redirect.addFlashAttribute("toastTipo", "success");
        redirect.addFlashAttribute("toastMensaje", "Aceptaste los términos y condiciones.");
        return "redirect:/chofer";
    }

    private static boolean tieneAceptacion(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a != null && AUTORIDAD.equals(a.getAuthority()));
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
}
