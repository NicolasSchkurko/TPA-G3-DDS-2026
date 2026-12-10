package ar.edu.utn.frba.ddsi.front.services;

import ar.edu.utn.frba.ddsi.front.clients.DonacionesClient;
import ar.edu.utn.frba.ddsi.front.clients.NotificacionesServicioClient;
import ar.edu.utn.frba.ddsi.front.dto.EntidadBeneficiariaDTO;
import ar.edu.utn.frba.ddsi.front.dto.NotificacionServicioDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El estado leído/no leído de las notificaciones del sistema debe ser el mismo en la bandeja
 * genérica y en la de entidad, sobre todo cuando la cuenta tiene varios roles. */
class EntidadContextNotificacionesTest {

    private static final UUID ID_ENTIDAD = UUID.randomUUID();
    private static final String SUB = "sub-123";

    private DonacionesClient donacionesClient;
    private SeguimientoService seguimientoService;
    private NotificacionesServicioClient notificacionesClient;
    private EntidadContext context;
    private Authentication authentication;
    private MockHttpServletRequest request;
    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        IdentidadService identidadService = mock(IdentidadService.class);
        donacionesClient = mock(DonacionesClient.class);
        seguimientoService = mock(SeguimientoService.class);
        notificacionesClient = mock(NotificacionesServicioClient.class);
        context = new EntidadContext(identidadService, donacionesClient, seguimientoService, notificacionesClient);

        OidcUser oidc = mock(OidcUser.class);
        when(oidc.getSubject()).thenReturn(SUB);
        authentication = new UsernamePasswordAuthenticationToken(
                oidc, "n/a", List.of(new SimpleGrantedAuthority("ROLE_ENTIDAD")));
        request = new MockHttpServletRequest();
        session = new MockHttpSession();

        EntidadBeneficiariaDTO entidad = new EntidadBeneficiariaDTO();
        entidad.setEmail("entidad@example.com");
        when(identidadService.entidadIdActual(authentication)).thenReturn(Optional.of(ID_ENTIDAD));
        when(donacionesClient.obtenerEntidadPorId(ID_ENTIDAD)).thenReturn(entidad);
        when(donacionesClient.obtenerNecesidadesDeEntidad(ID_ENTIDAD)).thenReturn(List.of());
    }

    @Test
    @DisplayName("Una notificación del sistema ya leída se muestra leída aunque la sesión no la tenga")
    void leeElEstadoPersistidoDeLaNotificacion() {
        when(notificacionesClient.listarPorDestinatario("entidad@example.com", 20))
                .thenReturn(List.of(notificacion("n-1")));
        when(notificacionesClient.listarLeidas(SUB)).thenReturn(Set.of("n-1"));

        List<NotificacionesDerivadasService.Notificacion> resultado =
                context.notificacionesServicio(request, authentication, session);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).leida()).isTrue();
    }

    @Test
    @DisplayName("Marcar leída una notificación del sistema la persiste por usuario")
    void marcaLeidaUnaNotificacionDelSistema() {
        context.marcarLeida(authentication, session, "svc-n-1");

        verify(notificacionesClient).marcarLeidas(SUB, Set.of("n-1"));
        assertThat(session.getAttribute("entidad.notifLeidas")).isNull();
    }

    @Test
    @DisplayName("Marcar leída una actividad derivada la guarda en la sesión")
    void marcaLeidaUnaActividadDerivada() {
        context.marcarLeida(authentication, session, "camino-abc");

        @SuppressWarnings("unchecked")
        Set<String> leidas = (Set<String>) session.getAttribute("entidad.notifLeidas");
        assertThat(leidas).contains("camino-abc");
    }

    @Test
    @DisplayName("Marcar todas persiste las del sistema y deja las derivadas en sesión")
    void marcaTodasMezclandoOrigenes() {
        when(notificacionesClient.listarPorDestinatario("entidad@example.com", 20))
                .thenReturn(List.of(notificacion("n-1")));
        when(notificacionesClient.listarLeidas(SUB)).thenReturn(Set.of());
        when(donacionesClient.obtenerDonacionesDeEntidad(ID_ENTIDAD)).thenReturn(List.of());
        when(seguimientoService.entregasPorDonacion()).thenReturn(Map.of());

        context.marcarTodasLeidas(request, authentication, session);

        verify(notificacionesClient).marcarLeidas(SUB, Set.of("n-1"));
    }

    private static NotificacionServicioDTO notificacion(String id) {
        NotificacionServicioDTO dto = new NotificacionServicioDTO();
        dto.setId(id);
        dto.setAsunto("Aviso");
        dto.setCuerpo("Detalle");
        dto.setFechaCreacion("2026-12-10T10:00:00");
        dto.setTipoMedioDeContacto("EMAIL");
        dto.setEstado("ENVIADA");
        return dto;
    }
}
