package ar.edu.utn.frba.ddsi.notificaciones.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.utn.frba.ddsi.notificaciones.config.SecurityConfig;
import ar.edu.utn.frba.ddsi.notificaciones.mappers.NotificacionMapper;
import ar.edu.utn.frba.ddsi.notificaciones.models.entities.mediodeenvio.MedioDeEnvioFactory;
import ar.edu.utn.frba.ddsi.notificaciones.services.LecturasNotificacionesService;
import ar.edu.utn.frba.ddsi.notificaciones.services.NotificadorService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureObservability
@WebMvcTest(controllers = NotificadorController.class)
@TestPropertySource(properties = {
        "seguridad.ips-internas=10.10.10.10",
        "seguridad.servicios-internos="
})
@Import({SecurityConfig.class, NotificacionesAclTest.MetricasDePrueba.class})
@DisplayName("ACL del servicio de notificaciones")
class NotificacionesAclTest {

    /** @WebMvcTest levanta los filtros pero no la autoconfiguración de métricas. */
    @TestConfiguration
    static class MetricasDePrueba {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificadorService notificadorService;
    @MockBean
    private NotificacionMapper notificacionMapper;
    @MockBean
    private MedioDeEnvioFactory medioDeEnvioFactory;
    @MockBean
    private LecturasNotificacionesService lecturasNotificacionesService;

    @Test
    @DisplayName("fuera de la allowlist responde 403")
    void fueraDeLaAllowlistEs403() throws Exception {
        mockMvc.perform(get("/api/notificaciones"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("desde una IP permitida el listado responde")
    void listadoDesdeIpPermitida() throws Exception {
        when(notificadorService.listar(isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/api/notificaciones")
                        .with(request -> {
                            request.setRemoteAddr("10.10.10.10");
                            return request;
                        }))
                .andExpect(status().isOk());
    }
}
