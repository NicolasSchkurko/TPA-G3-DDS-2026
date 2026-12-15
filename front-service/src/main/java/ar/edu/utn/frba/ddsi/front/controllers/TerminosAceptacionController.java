package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.config.TerminosAceptacionInterceptor;
import ar.edu.utn.frba.ddsi.front.terminos.RolTerminos;
import ar.edu.utn.frba.ddsi.front.terminos.TerminosSesion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

/** Aceptación de términos por rol. Se pide en el primer ingreso (o cuando cambia la versión del rol) antes de
 * entrar a las páginas privadas. */
@Controller
@RequestMapping(TerminosAceptacionInterceptor.RUTA_ACEPTACION)
public class TerminosAceptacionController {

    private static final Logger log = LoggerFactory.getLogger(TerminosAceptacionController.class);
    private static final String ERROR_ACEPTACION =
            "Tenés que aceptar los términos y condiciones para continuar.";
    private static final List<RolTerminos> ORDEN_DESTINO =
            List.of(RolTerminos.CHOFER, RolTerminos.ENTIDAD, RolTerminos.DONANTE, RolTerminos.ADMIN);

    private final KeycloakRegistrationClient keycloakRegistrationClient;

    public TerminosAceptacionController(KeycloakRegistrationClient keycloakRegistrationClient) {
        this.keycloakRegistrationClient = keycloakRegistrationClient;
    }

    @GetMapping
    public String formulario(Authentication authentication, HttpSession session, Model model) {
        Set<RolTerminos> roles = rolesDe(authentication);
        if (roles.isEmpty()) {
            return "redirect:/";
        }
        verificarAceptadas(authentication, roles, session);
        Set<RolTerminos> pendientes = pendientes(roles, session);
        if (pendientes.isEmpty()) {
            return "redirect:" + destino(session, roles);
        }
        model.addAttribute("rolesPendientes", etiquetas(pendientes));
        return "terminos/aceptacion";
    }

    @PostMapping
    public String aceptar(@RequestParam(name = "aceptaTerminos", required = false) String aceptaTerminos,
                          Authentication authentication,
                          HttpServletRequest request,
                          Model model) {
        Set<RolTerminos> roles = rolesDe(authentication);
        if (roles.isEmpty()) {
            return "redirect:/";
        }
        if (!"true".equalsIgnoreCase(aceptaTerminos)) {
            model.addAttribute("error", ERROR_ACEPTACION);
            model.addAttribute("rolesPendientes", etiquetas(pendientes(roles, request.getSession(false))));
            return "terminos/aceptacion";
        }
        String userId = subDe(authentication);
        if (userId == null) {
            log.warn("No se pudo identificar la cuenta de Keycloak para registrar la aceptación de términos.");
            model.addAttribute("error", "No pudimos identificar tu cuenta. Cerrá sesión e ingresá nuevamente.");
            model.addAttribute("rolesPendientes", etiquetas(pendientes(roles, request.getSession(false))));
            return "terminos/aceptacion";
        }

        Set<RolTerminos> pendientes = pendientes(roles, request.getSession(false));
        if (pendientes.isEmpty()) {
            return "redirect:" + destino(request.getSession(true), roles);
        }
        try {
            keycloakRegistrationClient.marcarTerminosAceptados(userId, pendientes);
        } catch (RuntimeException e) {
            log.error("No se pudo registrar la aceptación de términos del usuario {}: {}",
                    userId, e.getMessage());
            model.addAttribute("error",
                    "No pudimos registrar la aceptación. Intentá nuevamente o contactá a administración.");
            model.addAttribute("rolesPendientes", etiquetas(pendientes));
            return "terminos/aceptacion";
        }
        TerminosSesion.marcar(request.getSession(true), pendientes);
        return "redirect:" + destino(request.getSession(true), roles);
    }

    private void verificarAceptadas(Authentication authentication, Set<RolTerminos> roles, HttpSession session) {
        if (TerminosSesion.aceptados(session, roles)) {
            return;
        }
        String userId = subDe(authentication);
        if (userId == null) {
            return;
        }
        Map<RolTerminos, String> aceptadas = keycloakRegistrationClient.terminosAceptadosPorRol(userId);
        Set<RolTerminos> vigentes = EnumSet.noneOf(RolTerminos.class);
        for (RolTerminos rol : roles) {
            if (rol.getVersionActual().equals(aceptadas.get(rol))) {
                vigentes.add(rol);
            }
        }
        TerminosSesion.marcar(session, vigentes);
    }

    private static Set<RolTerminos> pendientes(Set<RolTerminos> roles, HttpSession session) {
        Set<RolTerminos> pendientes = EnumSet.noneOf(RolTerminos.class);
        for (RolTerminos rol : roles) {
            if (!TerminosSesion.aceptado(session, rol)) {
                pendientes.add(rol);
            }
        }
        return pendientes;
    }

    private static List<String> etiquetas(Set<RolTerminos> roles) {
        return roles.stream().map(RolTerminos::getEtiqueta).toList();
    }

    private static String destino(HttpSession session, Set<RolTerminos> roles) {
        if (session != null) {
            Object guardado = session.getAttribute(TerminosAceptacionInterceptor.ATRIBUTO_DESTINO);
            session.removeAttribute(TerminosAceptacionInterceptor.ATRIBUTO_DESTINO);
            if (guardado instanceof String destino && destino.startsWith("/") && !destino.startsWith("//")) {
                return destino;
            }
        }
        for (RolTerminos rol : ORDEN_DESTINO) {
            if (roles.contains(rol)) {
                return destinoDe(rol);
            }
        }
        return "/";
    }

    private static String destinoDe(RolTerminos rol) {
        return switch (rol) {
            case ADMIN -> "/admin";
            case DONANTE -> "/donante/mapa";
            case CHOFER -> "/chofer";
            case ENTIDAD -> "/entidad";
        };
    }

    private static Set<RolTerminos> rolesDe(Authentication authentication) {
        return authentication != null
                ? RolTerminos.desdeAutoridades(authentication.getAuthorities())
                : EnumSet.noneOf(RolTerminos.class);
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
