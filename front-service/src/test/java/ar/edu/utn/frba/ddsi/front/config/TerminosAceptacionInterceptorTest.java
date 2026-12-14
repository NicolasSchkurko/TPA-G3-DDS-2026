package ar.edu.utn.frba.ddsi.front.config;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.terminos.RolTerminos;
import ar.edu.utn.frba.ddsi.front.terminos.TerminosSesion;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TerminosAceptacionInterceptorTest {

    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final TerminosAceptacionInterceptor interceptor = new TerminosAceptacionInterceptor(keycloak);

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void dejaPasarSiLaSesionYaAceptoLaVersionVigenteDeTodosLosRoles() throws Exception {
        autenticar("sub-multi", "ROLE_DONANTE", "ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/donante/mapa");
        MockHttpSession session = new MockHttpSession();
        TerminosSesion.marcar(session, List.of(RolTerminos.DONANTE, RolTerminos.CHOFER));
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        verifyNoInteractions(keycloak);
    }

    @Test
    void dejaPasarSiKeycloakTieneLaAceptacionDelRol() throws Exception {
        autenticar("sub-chofer", "ROLE_CHOFER");
        when(keycloak.terminosAceptadosPorRol("sub-chofer"))
                .thenReturn(Map.of(RolTerminos.CHOFER, RolTerminos.CHOFER.getVersionActual()));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        assertTrue(TerminosSesion.aceptado(request.getSession(false), RolTerminos.CHOFER));
        verify(keycloak).terminosAceptadosPorRol("sub-chofer");
    }

    @Test
    void redirigeSiFaltaLaAceptacionDeAlgunRol() throws Exception {
        autenticar("sub-multi", "ROLE_DONANTE", "ROLE_CHOFER");
        when(keycloak.terminosAceptadosPorRol("sub-multi"))
                .thenReturn(Map.of(RolTerminos.CHOFER, RolTerminos.CHOFER.getVersionActual()));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/donante/mapa");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals("/aceptar-terminos", response.getRedirectedUrl());
        assertEquals("/donante/mapa",
                request.getSession(false).getAttribute(TerminosAceptacionInterceptor.ATRIBUTO_DESTINO));
        assertTrue(TerminosSesion.aceptado(request.getSession(false), RolTerminos.CHOFER));
        assertFalse(TerminosSesion.aceptado(request.getSession(false), RolTerminos.DONANTE));
    }

    @Test
    void vuelveAPedirSiLaVersionGuardadaEsAnterior() throws Exception {
        autenticar("sub-chofer", "ROLE_CHOFER");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(TerminosSesion.ATRIBUTO, Map.of("CHOFER", "v0"));
        when(keycloak.terminosAceptadosPorRol("sub-chofer")).thenReturn(Map.of(RolTerminos.CHOFER, "v0"));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals("/aceptar-terminos", response.getRedirectedUrl());
        assertFalse(TerminosSesion.aceptado(session, RolTerminos.CHOFER));
    }

    @Test
    void dejaPasarLaPropiaPaginaDeAceptacion() throws Exception {
        autenticar("sub-chofer", "ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                TerminosAceptacionInterceptor.RUTA_ACEPTACION);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        verifyNoInteractions(keycloak);
    }

    @Test
    void dejaPasarUsuariosSinRolDeLaAplicacion() throws Exception {
        autenticar("sub-sin-rol", "ROLE_OTRO");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/cuenta/roles");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        verifyNoInteractions(keycloak);
    }

    @Test
    void noGuardaDestinoCuandoLaNavegacionEsUnPost() throws Exception {
        autenticar("sub-chofer", "ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/chofer/entregas/1/entregar");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals("/aceptar-terminos", response.getRedirectedUrl());
        assertNull(request.getSession(false).getAttribute(TerminosAceptacionInterceptor.ATRIBUTO_DESTINO));
    }

    private static void autenticar(String sub, String... roles) {
        OidcUser user = mock(OidcUser.class);
        when(user.getSubject()).thenReturn(sub);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                user, "n/a",
                Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList()));
        SecurityContextHolder.setContext(context);
    }
}
