package ar.edu.utn.frba.ddsi.front;

import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.DonacionesGrpcClient;
import ar.edu.utn.frba.ddsi.front.clients.IncentivosClient;
import ar.edu.utn.frba.ddsi.front.clients.KeycloakRegistrationClient;
import ar.edu.utn.frba.ddsi.front.config.ProfileRedirectHandler;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDestacadaDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.DireccionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.PersonaDonanteDTO;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.client.RestClient;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(FrontApplicationTest.TestBeans.class)
class FrontApplicationTest {

    private static final UUID DONATION_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
    private static final UUID MAP_ONLY_DONATION_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174002");
    private static final UUID FEATURED_DONATION_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174003");
    private static final UUID ENTITY_ID = UUID.fromString("123e4567-e89b-12d3-a456-426614174004");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IncentivosClient incentivosClient;

    @MockBean
    private DonacionesGrpcClient donacionesGrpcClient;

    @MockBean
    private KeycloakRegistrationClient keycloakRegistrationClient;

    @Test
    void contextLoads() {
    }

    @Test
    void registerPageRenders() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"aceptaTerminos\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Acepto los")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/terminos\"")));
    }

    @Test
    void registerPagePreselectsDonorWhenRegistrationIsSuggested() throws Exception {
        mockMvc.perform(get("/register").param("tipoRegistro", "DONANTE"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "<option value=\"DONANTE\" selected=\"selected\">Donante</option>")));
    }

    @Test
    void donationFormRedirectsUnauthenticatedUsersToLogin() throws Exception {
        mockMvc.perform(get("/realizar-donacion"))
                .andExpect(status().is3xxRedirection())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Location", org.hamcrest.Matchers.containsString("/login")));
    }

    @Test
    void loginSuccessReturnsToSavedDonationForm() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/realizar-donacion");
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new HttpSessionRequestCache().saveRequest(request, response);

        new ProfileRedirectHandler().onAuthenticationSuccess(request, response,
                new UsernamePasswordAuthenticationToken("donante", "password",
                        List.of(new SimpleGrantedAuthority("ROLE_DONANTE"))));

        org.junit.jupiter.api.Assertions.assertEquals("/realizar-donacion", response.getRedirectedUrl());
    }

    @Test
    void loginSuccessForNonDonorDoesNotReturnToSavedDonationForm() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/realizar-donacion");
        request.setScheme("http");
        request.setServerName("localhost");
        request.setServerPort(8080);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new HttpSessionRequestCache().saveRequest(request, response);

        new ProfileRedirectHandler().onAuthenticationSuccess(request, response,
                new UsernamePasswordAuthenticationToken("entidad", "password",
                        List.of(new SimpleGrantedAuthority("ROLE_ENTIDAD"))));

        org.junit.jupiter.api.Assertions.assertEquals("/entidad", response.getRedirectedUrl());
    }

    @Test
    void donationFormShowsAuthenticatedDonorsOwnProfile() throws Exception {
        mockMvc.perform(get("/realizar-donacion").session(sessionWithRole("ROLE_DONANTE")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Perfil de prueba")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("<select class=\"form-select\" id=\"idDonante\""))));
    }

    @Test
    void donationFormSuggestsRegistrationForNonDonorAccounts() throws Exception {
        mockMvc.perform(get("/realizar-donacion").session(sessionWithRole("ROLE_ENTIDAD")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Registrarse")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tu cuenta no tiene el rol de donante.")));
    }

    @Test
    void termsPageIsPublicAndRendersLegalSections() throws Exception {
        mockMvc.perform(get("/terminos"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Términos y condiciones")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Política de privacidad")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/css/terminos.css")));
    }

    @Test
    void termsAcceptancePageRendersForChofers() throws Exception {
        mockMvc.perform(get("/aceptar-terminos").session(sessionWithRoleSinTerminos("ROLE_CHOFER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"aceptaTerminos\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Acepto los")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/terminos\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/css/aceptacion-terminos.css?v=2\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "class=\"panel terminos-card\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Chofer")));
    }

    @Test
    void choferPortalRedirectsToTermsUntilAccepted() throws Exception {
        mockMvc.perform(get("/chofer").session(sessionWithRoleSinTerminos("ROLE_CHOFER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/aceptar-terminos"));
    }

    @Test
    void donationDetailIsPublicAndShowsUnassignedEntity() throws Exception {
        mockMvc.perform(get("/donaciones/{id}", DONATION_ID))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("No asignada")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Camisas")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ROPA")))
                // Sin foto real no se carga un placeholder de stock: se usa el bloque CSS.
                .andExpect(content().string(org.hamcrest.Matchers.containsString("donation-cover-placeholder")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/css/detalle-donacion.css")));
    }

    @Test
    void donationDetailFallsBackToStockWhenPersistedImageFails() throws Exception {
        mockMvc.perform(get("/donaciones/{id}", FEATURED_DONATION_ID))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "class=\"donation-gallery-item\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "id=\"donationLightbox\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "aria-label=\"Foto anterior\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("onerror=")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/images/donaciones/")));
    }

    @Test
    void landingRendersFeaturedDonations() throws Exception {
        UUID featuredId = FEATURED_DONATION_ID;
        when(incentivosClient.obtenerDonacionesDestacadas()).thenReturn(List.of(
                new DonacionDestacadaDTO(
                        featuredId, LocalDateTime.of(2026, 5, 1, 10, 0),
                        12, "ALIMENTOS", "MERCEARIA", "Comedor Los Piletones")));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("Donaciones destacadas")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("Comedor Los Piletones")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("class=\"row-status delivered\"")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("aria-label=\"Estado: Entregada\"")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("data-estado=\"delivered\"")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(">Entregada</span>")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("data-latitude=\"-34.6538\"")))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("data-longitude=\"-58.4478\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-id=\"" + featuredId + "\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-image=\"https://example.com/featured-entrega.jpg\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "id=\"openEntitySearch\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "id=\"entitySearchModal\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-name=\"Entidad Renombrada\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "data-id=\"" + ENTITY_ID + "\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/donaciones/" + featuredId + "\"")))
                // Desde c0109306 la card se arma con la donación canónica de donaciones-service
                // (subcategoría "Fideos" en el mock), no con el payload de incentivos.
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fideos")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Últimas donaciones destacadas")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("map-only-donations"))));
    }

    @Test
    void landingOmitsFeaturedDonationThatIsNotDelivered() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(incentivosClient.obtenerDonacionesDestacadas()).thenReturn(List.of(
                new DonacionDestacadaDTO(
                        missingId, LocalDateTime.of(2026, 5, 1, 10, 0),
                        1, "ALIMENTOS", "Fideos", "Comedor Los Piletones")));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Fideos"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Todavía no hay donaciones destacadas")));
    }

    @Test
    void donationListIsPublic() throws Exception {
        mockMvc.perform(get("/donaciones"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pedido de donaciones")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("donaciones-filters")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Entregada")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "class=\"donacion-card\" href=\"/donaciones/" + MAP_ONLY_DONATION_ID + "\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(">Ver donación</a>"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "src=\"https://example.com/featured-entrega.jpg\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(">ENTREGADO<"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "https://example.com/camisas.jpg")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(">EN_TRASLADO<"))));
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        @Primary
        DonacionesClient testDonacionesClient(RestClient restClient, DonacionesGrpcClient donacionesGrpcClient) {
            return new DonacionesClient(restClient, donacionesGrpcClient, "http://localhost") {
                @Override
                public DonacionDTO obtenerDonacionPorId(UUID id) {
                    if (FEATURED_DONATION_ID.equals(id)) {
                        DonacionDTO donacion = new DonacionDTO();
                        donacion.setId(id);
                        donacion.setEstado("ENTREGADO");
                        donacion.setEntidadBeneficiaria("Comedor Los Piletones");
                        donacion.setIdEntidad(ENTITY_ID);
                        donacion.setSubcategoriaName("Fideos");
                        donacion.setImagenes(List.of("https://example.com/featured-entrega.jpg"));
                        return donacion;
                    }
                    if (!DONATION_ID.equals(id)) {
                        return null;
                    }
                    DonacionDTO donacion = new DonacionDTO();
                    donacion.setId(id);
                    donacion.setDescripcion("Abrigo");
                    donacion.setDonanteName("Donante de prueba");
                    donacion.setCategoriaBienName("ROPA");
                    donacion.setSubcategoriaName("Camisas");
                    donacion.setCantidadTotalBienes(20);
                    donacion.setEstado("EN_DEPOSITO");
                    return donacion;
                }

                @Override
                public java.util.List<DonacionDTO> obtenerTodasLasDonaciones() {
                    DonacionDTO entregada = new DonacionDTO();
                    entregada.setId(MAP_ONLY_DONATION_ID);
                    entregada.setEstado("ENTREGADO");
                    entregada.setEntidadBeneficiaria("Comedor Los Piletones");
                    entregada.setIdEntidad(ENTITY_ID);
                    entregada.setSubcategoriaName("Arroz");
                    entregada.setCategoriaBienName("ALIMENTOS");
                    entregada.setImagenes(List.of("https://example.com/arroz-entregado.jpg"));
                    DonacionDTO pendiente = new DonacionDTO();
                    pendiente.setId(UUID.randomUUID());
                    pendiente.setEstado("EN_DEPOSITO");
                    pendiente.setSubcategoriaName("Camisas");
                    pendiente.setImagenes(List.of("https://example.com/camisas.jpg"));
                    DonacionDTO destacada = new DonacionDTO();
                    destacada.setId(FEATURED_DONATION_ID);
                    destacada.setEstado("ENTREGADO");
                    destacada.setEntidadBeneficiaria("Comedor Los Piletones");
                    destacada.setIdEntidad(ENTITY_ID);
                    destacada.setCategoriaBienName("ALIMENTOS");
                    destacada.setSubcategoriaName("MERCEARIA");
                    destacada.setCantidadTotalBienes(12);
                    destacada.setFechaEntrega(java.time.LocalDate.of(2026, 5, 1));
                    return List.of(destacada, entregada, pendiente);
                }

                @Override
                public java.util.List<PersonaDonanteDTO> buscarDonantesPorCorreo(String correo) {
                    if (!"donante@example.com".equals(correo)) {
                        return Collections.emptyList();
                    }
                    PersonaDonanteDTO donante = new PersonaDonanteDTO();
                    donante.setId(UUID.fromString("123e4567-e89b-12d3-a456-426614174001"));
                    donante.setTipoPersona("HUMANA");
                    donante.setNombre("Perfil");
                    donante.setApellido("de prueba");
                    return List.of(donante);
                }

                @Override
                public List<EntidadBeneficiariaDTO> obtenerEntidades() {
                    DireccionDTO direccion = new DireccionDTO();
                    direccion.setLatitud(-34.6538);
                    direccion.setLongitud(-58.4478);
                    direccion.setCiudad("Villa Soldati");
                    EntidadBeneficiariaDTO entidad = new EntidadBeneficiariaDTO();
                    entidad.setId(ENTITY_ID);
                    // Nombre distinto al de la donación: el mapa une por id, no por razón social.
                    entidad.setRazonSocial("Entidad Renombrada");
                    entidad.setDireccion(direccion);
                    return List.of(entidad);
                }
            };
        }
    }

    private static MockHttpSession sessionWithRole(String role) {
        MockHttpSession session = sessionWithRoleSinTerminos(role);
        ar.edu.utn.frba.ddsi.front.terminos.RolTerminos.desdeRol(
                        role.startsWith("ROLE_") ? role.substring("ROLE_".length()) : role)
                .ifPresent(rol -> ar.edu.utn.frba.ddsi.front.terminos.TerminosSesion.marcar(session, rol));
        return session;
    }

    private static MockHttpSession sessionWithRoleSinTerminos(String role) {
        OidcUser user = new OidcUser() {
            @Override
            public Map<String, Object> getClaims() {
                return Map.of("sub", "sub-prueba", "email", "donante@example.com");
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
                return Map.of("email", "donante@example.com");
            }

            @Override
            public List<SimpleGrantedAuthority> getAuthorities() {
                return List.of(new SimpleGrantedAuthority(role));
            }

            @Override
            public String getName() {
                return "donante@example.com";
            }
        };
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(user, "password",
                List.of(new SimpleGrantedAuthority(role))));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }
}
