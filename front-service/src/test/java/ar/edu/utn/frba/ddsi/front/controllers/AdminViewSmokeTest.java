package ar.edu.utn.frba.ddsi.front.controllers;

import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.ConfiguracionApiClient;
import ar.edu.utn.frba.ddsi.front.clients.IncentivosClient;
import ar.edu.utn.frba.ddsi.front.clients.LogisticasClient;
import ar.edu.utn.frba.ddsi.front.dto.CamionDTO;
import ar.edu.utn.frba.ddsi.front.dto.ChoferDTO;
import ar.edu.utn.frba.ddsi.front.dto.DireccionDTO;
import ar.edu.utn.frba.ddsi.front.dto.DonacionDTO;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.PersonaDonanteDTO;
import ar.edu.utn.frba.ddsi.front.dto.PageResponse;
import ar.edu.utn.frba.ddsi.front.dto.incentivos.IncentivosAdminDTOs;
import ar.edu.utn.frba.ddsi.front.dto.logistica.LogisticaDTOs;
import ar.edu.utn.frba.ddsi.front.services.AdminResumenService;
import ar.edu.utn.frba.ddsi.front.services.SeguimientoTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminViewSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DonacionesClient donacionesClient;

    @MockBean
    private IncentivosClient incentivosClient;

    @MockBean
    private LogisticasClient logisticasClient;

    @MockBean
    private AdminResumenService adminResumenService;

    @MockBean
    private SeguimientoTokenService seguimientoTokenService;

    @MockBean
    private ConfiguracionApiClient configuracionApiClient;

    @Test
    void adminViewsRenderWithoutBrokenTemplates() throws Exception {
        UUID idMision = UUID.randomUUID();
        IncentivosAdminDTOs.Mision mision = new IncentivosAdminDTOs.Mision();
        mision.setIdMision(idMision);
        mision.setNombreMision("Primera misión");
        mision.setDescripcion("Descripción");

        IncentivosAdminDTOs.Categoria categoria = new IncentivosAdminDTOs.Categoria();
        categoria.setIdCategoria(UUID.randomUUID());
        categoria.setNombre("Principiantes");
        categoria.setPosicionSecuencia(1);
        categoria.setMisiones(List.of(idMision));

        when(donacionesClient.obtenerDonantes()).thenReturn(List.of());
        when(donacionesClient.obtenerEntidades()).thenReturn(List.of());
        when(donacionesClient.obtenerTodasLasDonaciones()).thenReturn(List.of());
        when(incentivosClient.obtenerMisiones()).thenReturn(List.of(mision));
        when(incentivosClient.obtenerCategorias()).thenReturn(List.of(categoria));
        when(logisticasClient.obtenerCamiones()).thenReturn(List.of());
        when(logisticasClient.obtenerRutas()).thenReturn(List.of());
        when(logisticasClient.obtenerEntregasNoRecibidas()).thenReturn(null);
        when(logisticasClient.obtenerRutasActivas()).thenReturn(List.of());
        when(configuracionApiClient.listar(anyString())).thenReturn(List.of());

        when(donacionesClient.obtenerDonantesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(donacionesClient.obtenerEntidadesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(donacionesClient.obtenerDonacionesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(donacionesClient.obtenerResultadosMatchmakingPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of()));
        when(incentivosClient.obtenerMisionesPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of(mision)));
        when(incentivosClient.obtenerCategoriasPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of(categoria)));
        when(incentivosClient.obtenerRankingsPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of()));
        when(logisticasClient.obtenerCamionesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(logisticasClient.obtenerChoferesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(logisticasClient.obtenerRutasPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of()));
        when(logisticasClient.obtenerEntregasNoRecibidasPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of()));

        when(donacionesClient.obtenerResultadosMatchmaking()).thenReturn(List.of());
        when(adminResumenService.obtenerResumen()).thenReturn(new AdminResumenService.Resumen());
        when(donacionesClient.obtenerCatalogoCategorias()).thenReturn(CATALOGO);
        when(donacionesClient.obtenerDonacionPorId(ID_DONACION)).thenReturn(donacionEnDeposito());

        for (String path : List.of("/admin", "/admin/donaciones", "/admin/donaciones?vista=matchmaking",
                "/admin/entidades", "/admin/donantes", "/admin/donaciones/nuevo",
                "/admin/donaciones/" + ID_DONACION + "/editar",
                "/admin/donantes/nuevo", "/admin/entidades/nuevo", "/admin/logistica",
                "/admin/camiones/nuevo", "/admin/choferes/nuevo",
                "/admin/rutas", "/admin/rutas?vista=no-recibidas",
                "/admin/configuraciones",
                "/admin/donaciones?vista=vencidas", "/admin/donantes/importar/" + java.util.UUID.randomUUID(),
                "/admin/incentivos", "/admin/incentivos/rankings")) {
            mockMvc.perform(get(path).session(sessionAdmin()))
                    .andExpect(status().isOk());
        }

        String adminPage = mockMvc.perform(get("/admin").session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(adminPage).contains("Ver métricas");
        assertThat(adminPage).contains("http://localhost:3000");

        String rankingsPage = mockMvc.perform(get("/admin/incentivos/rankings").session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(rankingsPage).contains("max=\"" + java.time.YearMonth.now() + "\"");
        assertThat(rankingsPage).contains("snapshot parcial");

        String incentivesPage = mockMvc.perform(get("/admin/incentivos")
                        .session(sessionAdmin())
                        .flashAttr("toastMensaje", "No se pudo eliminar la categoría")
                        .flashAttr("toastTipo", "error"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(incentivesPage).containsPattern(
                "(?s)<form method=\"post\" id=\"deleteForm\" action=\"#\">\\s*"
                        + "<input type=\"hidden\" name=\"_csrf\" value=\"[^\"]+\"");
        assertThat(incentivesPage).contains("src=\"/js/core/toast.js\"");
    }

    /** Categoría y subcategoría tienen que ser selects alimentados por el catálogo, no texto libre. */
    @Test
    void adminDonorAndEntityListsLinkToPublicProfiles() throws Exception {
        UUID idDonante = UUID.randomUUID();
        UUID idEntidad = UUID.randomUUID();
        PersonaDonanteDTO donante = new PersonaDonanteDTO();
        donante.setId(idDonante);
        donante.setNombre("Ana");
        donante.setApellido("Demo");
        donante.setTipoPersona("HUMANA");
        EntidadBeneficiariaDTO entidad = new EntidadBeneficiariaDTO();
        entidad.setId(idEntidad);
        entidad.setRazonSocial("Comedor Demo");
        entidad.setActiva(true);
        DireccionDTO direccion = new DireccionDTO();
        direccion.setCalleUno("Av. Perito Moreno");
        direccion.setAltura(2400);
        direccion.setCiudad("Villa Soldati");
        entidad.setDireccion(direccion);

        when(donacionesClient.obtenerDonantes()).thenReturn(List.of(donante));
        when(donacionesClient.obtenerEntidades()).thenReturn(List.of(entidad));
        when(donacionesClient.obtenerDonantesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(donante)));
        when(donacionesClient.obtenerEntidadesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(entidad)));
        when(donacionesClient.obtenerNecesidadesDeEntidad(idEntidad)).thenReturn(List.of());

        assertThat(mockMvc.perform(get("/admin/donantes").session(sessionAdmin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("/perfil/donante/" + idDonante);
        assertThat(mockMvc.perform(get("/admin/entidades").session(sessionAdmin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("/perfil/entidad/" + idEntidad);
    }

    @Test
    void adminLogisticsListsRenderWithData() throws Exception {
        CamionDTO camion = new CamionDTO("AA123BB", 10.0, 2.0, 800.0, true);
        ChoferDTO chofer = new ChoferDTO("Ana Chofer", true);
        chofer.setIdChofer(UUID.randomUUID());
        chofer.setEmail("ana@ddsi.local");
        chofer.setActivo(true);

        LogisticaDTOs.Ruta ruta = new LogisticaDTOs.Ruta();
        ruta.setIdRuta(UUID.randomUUID());
        LogisticaDTOs.Camion camionRuta = new LogisticaDTOs.Camion();
        camionRuta.setPatente("AB123CD");
        ruta.setCamionAsignado(camionRuta);
        ruta.setEstado("EN_CURSO");
        ruta.setFechaProgramada(LocalDate.of(2026, 11, 13));
        ruta.setParadas(List.of());

        LogisticaDTOs.Bien bien = new LogisticaDTOs.Bien();
        bien.setIdDonacion(UUID.randomUUID());
        bien.setCantidad(3);
        bien.setUnidadDeMedida("UNIDADES");
        bien.setEstado("NO_RECIBIDA");
        bien.setFechaCambioEstado(LocalDateTime.of(2026, 11, 13, 10, 0));
        LogisticaDTOs.DireccionLogistica destino = new LogisticaDTOs.DireccionLogistica();
        destino.setCalleUno("Av. Perito Moreno");
        destino.setAltura(2400);
        destino.setCiudad("Villa Soldati");
        bien.setEntidadDestino(destino);
        LogisticaDTOs.Bienes bienes = new LogisticaDTOs.Bienes();
        bienes.setBienes(List.of(bien));

        when(logisticasClient.obtenerCamiones()).thenReturn(List.of(camion));
        when(logisticasClient.obtenerChoferes()).thenReturn(List.of(chofer));
        when(logisticasClient.obtenerRutas()).thenReturn(List.of(ruta));
        when(logisticasClient.obtenerCamionesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(camion)));
        when(logisticasClient.obtenerChoferesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(chofer)));
        when(logisticasClient.obtenerRutasPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(ruta)));
        when(logisticasClient.obtenerEntregasNoRecibidasPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of(bien)));
        when(seguimientoTokenService.generar(ruta.getIdRuta())).thenReturn("token-opaco");
        when(logisticasClient.obtenerEntregasNoRecibidas()).thenReturn(bienes);

        assertThat(mockMvc.perform(get("/admin/logistica").session(sessionAdmin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("AA123BB").contains("Disponible").contains("Ana Chofer").contains("ana@ddsi.local");
        // Las URLs viejas se conservan como redirects a las tabs de Logística.
        mockMvc.perform(get("/admin/camiones").session(sessionAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/logistica#camiones"));
        mockMvc.perform(get("/admin/choferes").session(sessionAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/logistica#choferes"));
        assertThat(mockMvc.perform(get("/admin/rutas").session(sessionAdmin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("AB123CD").contains("/seguimiento/token-opaco").contains("13/11/2026");
        assertThat(mockMvc.perform(get("/admin/rutas?vista=no-recibidas").session(sessionAdmin()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Av. Perito Moreno 2400").contains("Reingresar");
        // La URL vieja se conserva como redirect a la vista dentro de Rutas.
        mockMvc.perform(get("/admin/entregas-no-recibidas").session(sessionAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/rutas?vista=no-recibidas"));
    }

    @Test
    void donationFormsOfferCatalogSelectsInsteadOfFreeText() throws Exception {
        when(donacionesClient.obtenerDonantes()).thenReturn(List.of());
        when(donacionesClient.obtenerCatalogoCategorias()).thenReturn(CATALOGO);
        when(donacionesClient.obtenerDonacionPorId(ID_DONACION)).thenReturn(donacionEnDeposito());

        for (String path : List.of("/admin/donaciones/nuevo",
                "/admin/donaciones/" + ID_DONACION + "/editar")) {
            String html = mockMvc.perform(get(path).session(sessionAdmin()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();

            assertThat(html)
                    .as("%s tiene que usar selects del catálogo para categoría y subcategoría", path)
                    .contains("selector-categoria-bien")
                    .contains("selector-subcategoria-bien")
                    .doesNotContain("data-campo=\"categoria\" placeholder")
                    .doesNotContain("type=\"text\" class=\"form-control\" data-campo=\"categoria\"")
                    .doesNotContain("type=\"text\" class=\"form-control\" data-campo=\"subcategoria\"");

            // Las opciones salen del catálogo real, y la subcategoría se renderiza completa para que
            // th:field pueda marcar la que el bien ya tenía (el JS la filtra después por categoría).
            assertThat(html).as("%s tiene que listar las categorías del catálogo", path)
                    .contains("value=\"Abrigo\"")
                    .contains("value=\"ALIMENTOS\"")
                    .contains("value=\"Frazadas\"")
                    .contains("value=\"Leche en polvo\"");

            // El JS necesita el catálogo para encadenar los dos selects.
            assertThat(html).as("%s tiene que publicar window.CATALOGO", path)
                    .contains("window.CATALOGO");
        }
    }

    @Test
    void adminDonationViewOffersConfirmarIngresoForPendingDonation() throws Exception {
        DonacionDTO pendiente = donacionEnDeposito();
        pendiente.setEstado("PENDIENTE_INGRESO");
        when(donacionesClient.obtenerTodasLasDonaciones()).thenReturn(List.of(pendiente));
        when(donacionesClient.obtenerDonacionesPagina(anyInt(), anyInt(), any(), any()))
                .thenReturn(pagina(List.of(pendiente)));
        when(donacionesClient.obtenerDonacionPorId(ID_DONACION)).thenReturn(pendiente);
        when(donacionesClient.obtenerCatalogoCategorias()).thenReturn(CATALOGO);

        String html = mockMvc.perform(get("/admin/donaciones").session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html)
                .contains("Pendiente de ingreso")
                .contains("Confirmar ingreso")
                .contains("estado-pendiente-ingreso");

        String editHtml = mockMvc.perform(get("/admin/donaciones/" + ID_DONACION + "/editar")
                        .session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(editHtml).contains("todavía no ingresó al depósito");
    }

    /** Sin catálogo el alta avisa en vez de dejar elegir nada: el backend rechazaría el alta igual. */
    @Test
    void donationFormWarnsWhenCatalogIsEmpty() throws Exception {
        when(donacionesClient.obtenerDonantes()).thenReturn(List.of());
        when(donacionesClient.obtenerCatalogoCategorias()).thenReturn(Map.of());

        String html = mockMvc.perform(get("/admin/donaciones/nuevo").session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("El catálogo de categorías está vacío");
    }

    @Test
    void adminDonationsUsesServerSideFiltersAndPagination() throws Exception {
        DonacionDTO d = donacionEnDeposito();
        when(donacionesClient.obtenerDonacionesPagina(eq(1), eq(10), eq("arroz"), eq("EN_DEPOSITO")))
                .thenReturn(paginaConTotal(List.of(d), 25, 3));
        when(donacionesClient.obtenerResultadosMatchmakingPagina(anyInt(), anyInt(), any()))
                .thenReturn(pagina(List.of()));

        String html = mockMvc.perform(get("/admin/donaciones?q=arroz&estado=EN_DEPOSITO&page=1")
                        .session(sessionAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        verify(donacionesClient).obtenerDonacionesPagina(1, 10, "arroz", "EN_DEPOSITO");
        assertThat(html)
                .contains("Mostrando 11–20 de 25")
                .contains("page=2")
                .contains("q=arroz");
    }

    private static <T> PageResponse<T> paginaConTotal(List<T> contenido, long total, int totalPaginas) {
        PageResponse<T> respuesta = new PageResponse<>(contenido);
        respuesta.setTotalElements(total);
        respuesta.setTotalPages(totalPaginas);
        return respuesta;
    }

    private static <T> PageResponse<T> pagina(List<T> contenido) {
        PageResponse<T> respuesta = new PageResponse<>(contenido);
        respuesta.setTotalElements(contenido.size());
        respuesta.setTotalPages(contenido.isEmpty() ? 0 : 1);
        return respuesta;
    }

    private static final UUID ID_DONACION = UUID.fromString("9b3520f3-99c7-42e1-ad1d-04dc0b7b31d6");

    private static final Map<String, List<String>> CATALOGO = new java.util.LinkedHashMap<>(Map.of(
            "Abrigo", List.of("Frazadas"),
            "ALIMENTOS", List.of("Arroz", "Leche en polvo")));

    /** EN_DEPOSITO para que la pantalla de edición muestre los bienes editables (los selects). */
    private static ar.edu.utn.frba.ddsi.front.dto.DonacionDTO donacionEnDeposito() {
        ar.edu.utn.frba.ddsi.front.dto.DonacionDTO donacion =
                new ar.edu.utn.frba.ddsi.front.dto.DonacionDTO();
        donacion.setId(ID_DONACION);
        donacion.setDonanteName("Mateo Galanti");
        donacion.setDescripcion("Segmento de donación: Frazadas");
        donacion.setEstado("EN_DEPOSITO");
        donacion.setCategoriaBienName("Abrigo");
        donacion.setSubcategoriaName("Frazadas");
        donacion.setCantidadTotalBienes(30);

        ar.edu.utn.frba.ddsi.front.dto.BienDonacionDTO bien =
                new ar.edu.utn.frba.ddsi.front.dto.BienDonacionDTO();
        bien.setDescripcion("frazadas");
        bien.setCategoria("Abrigo");
        bien.setSubcategoria("Frazadas");
        bien.setCantidad(30);
        bien.setUnidadDeMedida("UNIDADES");
        bien.setTipoBien("CON_ESTADO");
        bien.setUsado(false);
        donacion.setBienes(new java.util.ArrayList<>(List.of(bien)));
        return donacion;
    }

    private static MockHttpSession sessionAdmin() {
        OidcUser user = new OidcUser() {
            @Override public Map<String, Object> getClaims() { return Map.of("email", "admin@ddsi.local"); }
            @Override public OidcUserInfo getUserInfo() { return null; }
            @Override public OidcIdToken getIdToken() { return null; }
            @Override public Map<String, Object> getAttributes() { return getClaims(); }
            @Override public List<SimpleGrantedAuthority> getAuthorities() {
                return List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));
            }
            @Override public String getName() { return "admin@ddsi.local"; }
        };
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(
                user, "password", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        ar.edu.utn.frba.ddsi.front.terminos.TerminosSesion.marcar(
                session, ar.edu.utn.frba.ddsi.front.terminos.RolTerminos.ADMIN);
        return session;
    }
}
