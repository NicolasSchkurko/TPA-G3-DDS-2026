package ar.edu.utn.frba.ddsi.front.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChoferTerminosInterceptorTest {

    private final ChoferTerminosInterceptor interceptor = new ChoferTerminosInterceptor();

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void dejaPasarSiLaCuentaYaTieneElRolDeAceptacion() throws Exception {
        autenticar("ROLE_CHOFER", "ROLE_TERMINOS_ACEPTADOS");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void dejaPasarSiLaSesionYaRegistroLaAceptacion() throws Exception {
        autenticar("ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        request.getSession(true).setAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION, true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void redirigeALaAceptacionSiElChoferTodaviaNoAcepto() throws Exception {
        autenticar("ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals("/chofer/terminos", response.getRedirectedUrl());
    }

    @Test
    void dejaPasarLaPropiaPaginaDeAceptacion() throws Exception {
        autenticar("ROLE_CHOFER");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/chofer/terminos");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
    }

    private static void autenticar(String... roles) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                "chofer@example.com", "n/a",
                Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList()));
        SecurityContextHolder.setContext(context);
    }
}
