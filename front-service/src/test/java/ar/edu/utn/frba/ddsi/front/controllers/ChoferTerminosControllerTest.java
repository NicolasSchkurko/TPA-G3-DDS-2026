package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.config.ChoferTerminosInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChoferTerminosControllerTest {

    private final KeycloakRegistrationClient keycloak = mock(KeycloakRegistrationClient.class);
    private final ChoferTerminosController controller = new ChoferTerminosController(keycloak);

    @Test
    void muestraElFormularioSiTodaviaNoAcepto() {
        when(keycloak.terminosAceptados("sub-chofer")).thenReturn(false);

        assertEquals("chofer/terminos", controller.formulario(autenticacion(), new MockHttpSession()));
        verify(keycloak).terminosAceptados("sub-chofer");
    }

    @Test
    void redirigeAlPortalSiYaAcepto() {
        when(keycloak.terminosAceptados("sub-chofer")).thenReturn(true);
        MockHttpSession session = new MockHttpSession();

        assertEquals("redirect:/chofer", controller.formulario(autenticacion(), session));
        assertEquals(Boolean.TRUE,
                session.getAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION));
    }

    @Test
    void redirigeAlPortalSiLaSesionYaRegistroLaAceptacion() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION, true);

        assertEquals("redirect:/chofer", controller.formulario(autenticacion(), session));
        verifyNoInteractions(keycloak);
    }

    @Test
    void rechazaLaAceptacionSinTildarElCheckbox() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        assertEquals("chofer/terminos",
                controller.aceptar(null, autenticacion(), request, model, redirect));
        assertEquals("Tenés que aceptar los términos y condiciones para usar el portal de choferes.",
                model.getAttribute("error"));
        verifyNoInteractions(keycloak);
        assertNull(request.getSession(false));
    }

    @Test
    void registraLaAceptacionYRedirigeAlPortal() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        assertEquals("redirect:/chofer",
                controller.aceptar("true", autenticacion(), request, model, redirect));

        verify(keycloak).marcarTerminosAceptados("sub-chofer");
        assertEquals(Boolean.TRUE,
                request.getSession(false).getAttribute(ChoferTerminosInterceptor.ATRIBUTO_SESION));
    }

    @Test
    void informaSiNoSePudoRegistrarLaAceptacion() {
        doThrow(new IllegalStateException("Keycloak no disponible"))
                .when(keycloak).marcarTerminosAceptados("sub-chofer");
        MockHttpServletRequest request = new MockHttpServletRequest();
        ExtendedModelMap model = new ExtendedModelMap();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        assertEquals("chofer/terminos",
                controller.aceptar("true", autenticacion(), request, model, redirect));

        assertNotNull(model.getAttribute("error"));
        assertNull(request.getSession(false));
    }

    private static Authentication autenticacion(String... autoridadesExtra) {
        OidcUser user = new OidcUser() {
            @Override
            public Map<String, Object> getClaims() {
                return Map.of("sub", "sub-chofer", "email", "chofer@example.com");
            }

            @Override
            public OidcUserInfo getUserInfo() {
                return null;
            }

            @Override
            public OidcIdToken getIdToken() {
                return null;
            }

            @Override
            public Map<String, Object> getAttributes() {
                return getClaims();
            }

            @Override
            public List<SimpleGrantedAuthority> getAuthorities() {
                return List.of(new SimpleGrantedAuthority("ROLE_CHOFER"));
            }

            @Override
            public String getName() {
                return "chofer@example.com";
            }
        };
        List<GrantedAuthority> autoridades = new ArrayList<>();
        autoridades.add(new SimpleGrantedAuthority("ROLE_CHOFER"));
        for (String autoridad : autoridadesExtra) {
            autoridades.add(new SimpleGrantedAuthority(autoridad));
        }
        return new UsernamePasswordAuthenticationToken(user, "n/a", autoridades);
    }
}
