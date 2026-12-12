package ar.edu.utn.frba.ddsi.front.config;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChoferTerminosInterceptorTest {

    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final ChoferTerminosInterceptor interceptor = new ChoferTerminosInterceptor(keycloak);

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void dejaPasarSiLaCuentaYaAceptoLaVersionVigente() throws Exception {
        autenticar("ROLE_CHOFER");
        when(keycloak.terminosAceptados("sub-chofer")).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        assertEquals(Boolean.TRUE,
                request.getSession(false).getAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION));
    }

    @Test
    void dejaPasarSiLaSesionYaRegistroLaAceptacion() throws Exception {
        autenticar("ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        request.getSession(true).setAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION, true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        verifyNoInteractions(keycloak);
    }

    @Test
    void redirigeALaAceptacionSiElChoferTodaviaNoAcepto() throws Exception {
        autenticar("ROLE_CHOFER");
        when(keycloak.terminosAceptados("sub-chofer")).thenReturn(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals("/chofer/terminos", response.getRedirectedUrl());
        verify(keycloak).terminosAceptados("sub-chofer");
    }

    @Test
    void dejaPasarLaPropiaPaginaDeAceptacion() throws Exception {
        autenticar("ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer/terminos");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
        verifyNoInteractions(keycloak);
    }

    private static void autenticar(String... roles) {
        OidcUser user = mock(OidcUser.class);
        when(user.getSubject()).thenReturn("sub-chofer");
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                user, "n/a",
                Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList()));
        SecurityContextHolder.setContext(context);
    }
}
