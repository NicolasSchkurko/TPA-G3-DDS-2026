package ar.edu.utn.frba.ddsi.front.clients;

import ar.edu.utn.frba.ddsi.front.terminos.RolTerminos;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withCreatedEntity;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KeycloakRegistrationClientTest {

    private static final URI USUARIO_LOCATION =
            URI.create("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1");

    private void esperarAlta(MockRestServiceServer server, boolean emailVerificadoEsperado) {
        server.expect(requestTo("http://keycloak/admin/realms/realm/users"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> {
                    String body = ((MockClientHttpRequest) request).getBodyAsString();
                    @SuppressWarnings("unchecked")
                    Map<String, Object> json = new com.fasterxml.jackson.databind.ObjectMapper()
                            .readValue(body, Map.class);
                    assertEquals(emailVerificadoEsperado, json.get("emailVerified"));
                })
                .andRespond(withCreatedEntity(USUARIO_LOCATION));
    }

    @Test
    void conVerificacionDesactivadaCreaLaCuentaConEmailVerificado() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", false);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        esperarAlta(server, true);
        // asignarRoles pide un token nuevo antes de buscar el rol.
        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/roles/DONANTE"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"role-id\",\"name\":\"DONANTE\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1/role-mappings/realm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        client.crearUsuario("ana-donante", "password-segura", "ana@example.com", "DONANTE", "Ana", "Pérez");

        server.verify();
    }

    @Test
    void conVerificacionActivadaCreaLaCuentaSinEmailVerificado() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        esperarAlta(server, false);
        // asignarRoles pide un token nuevo antes de buscar el rol.
        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/roles/DONANTE"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"role-id\",\"name\":\"DONANTE\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1/role-mappings/realm"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        client.crearUsuario("ana-donante", "password-segura", "ana@example.com", "DONANTE", "Ana", "Pérez");

        server.verify();
    }

    @Test
    void marcarEmailVerificadoActualizaLaCuenta() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json("{\"emailVerified\":true}"))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        client.marcarEmailVerificado("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1");

        server.verify();
    }

    @Test
    void marcarTerminosAceptadosGuardaLaVersionYLaFechaDelRolConservandoElPerfil() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":"07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1","username":"chofer",
                         "email":"chofer@example.com","firstName":"Chofer","lastName":"DDSI",
                         "emailVerified":true,"attributes":{"locale":["es"]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.username").value("chofer"))
                .andExpect(jsonPath("$.email").value("chofer@example.com"))
                .andExpect(jsonPath("$.firstName").value("Chofer"))
                .andExpect(jsonPath("$.lastName").value("DDSI"))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.attributes.locale[0]").value("es"))
                .andExpect(jsonPath("$.attributes.terminosAceptadosChofer[0]")
                        .value(RolTerminos.CHOFER.getVersionActual()))
                .andExpect(jsonPath("$.attributes.terminosAceptadosEnChofer[0]").exists())
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"attributes":{"terminosAceptadosChofer":["v1"],
                         "terminosAceptadosEnChofer":["2026-12-11T12:00:00Z"]}}
                        """, MediaType.APPLICATION_JSON));

        client.marcarTerminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1", RolTerminos.CHOFER);

        server.verify();
    }

    @Test
    void marcarTerminosAceptadosDescartaLosAtributosViejosDelChofer() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"username":"chofer","attributes":{"locale":["es"],
                         "terminosAceptados":["v1"],"terminosAceptadosEn":["2026-12-11T12:00:00Z"]}}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.attributes.locale[0]").value("es"))
                .andExpect(jsonPath("$.attributes.terminosAceptados").doesNotExist())
                .andExpect(jsonPath("$.attributes.terminosAceptadosEn").doesNotExist())
                .andExpect(jsonPath("$.attributes.terminosAceptadosChofer[0]").value("v1"))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":{\"terminosAceptadosChofer\":[\"v1\"]}}",
                        MediaType.APPLICATION_JSON));

        client.marcarTerminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1", RolTerminos.CHOFER);

        server.verify();
    }

    @Test
    void marcarTerminosAceptadosDeVariosRolesGuardaUnAtributoPorRol() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"username\":\"multi\",\"attributes\":{}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.attributes.terminosAceptadosDonante[0]").value("v1"))
                .andExpect(jsonPath("$.attributes.terminosAceptadosChofer[0]").value("v1"))
                .andExpect(jsonPath("$.attributes.terminosAceptadosEntidad").doesNotExist())
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"attributes":{"terminosAceptadosDonante":["v1"],
                         "terminosAceptadosChofer":["v1"]}}
                        """, MediaType.APPLICATION_JSON));

        client.marcarTerminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1",
                java.util.List.of(RolTerminos.DONANTE, RolTerminos.CHOFER));

        server.verify();
    }

    @Test
    void marcarTerminosAceptadosFallaSiKeycloakNoPersisteElAtributo() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"username\":\"chofer\",\"emailVerified\":true}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":{}}", MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class,
                () -> client.marcarTerminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1",
                        RolTerminos.CHOFER));

        server.verify();
    }

    @Test
    void terminosAceptadosDevuelveTrueSoloConLaVersionVigente() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":{\"terminosAceptadosChofer\":[\"v1\"]}}",
                        MediaType.APPLICATION_JSON));

        assertTrue(client.terminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1", RolTerminos.CHOFER));

        server.verify();
    }

    @Test
    void terminosAceptadosDevuelveFalseSiLaVersionEsAnterior() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":{\"terminosAceptadosChofer\":[\"v0\"]}}",
                        MediaType.APPLICATION_JSON));

        assertFalse(client.terminosAceptados("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1", RolTerminos.CHOFER));

        server.verify();
    }

    @Test
    void laAceptacionDeUnRolNoCubreAOtroRol() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KeycloakRegistrationClient client = new KeycloakRegistrationClient(builder,
                "http://keycloak/token", "http://keycloak/admin", "realm", "front-registration", "secreto", true);

        server.expect(requestTo("http://keycloak/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://keycloak/admin/realms/realm/users/07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"attributes\":{\"terminosAceptadosChofer\":[\"v1\"]}}",
                        MediaType.APPLICATION_JSON));

        Map<RolTerminos, String> aceptadas =
                client.terminosAceptadosPorRol("07fe57d2-7b6a-4a61-a86f-cf2f69a6e8d1");

        assertEquals("v1", aceptadas.get(RolTerminos.CHOFER));
        assertFalse(aceptadas.containsKey(RolTerminos.DONANTE));

        server.verify();
    }
}
