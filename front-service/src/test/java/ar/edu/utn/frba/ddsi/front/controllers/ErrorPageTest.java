package ar.edu.utn.frba.ddsi.front.controllers;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** La página de error tiene que ser la propia (no la de Tomcat) y visible sin sesión. */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorPageTest {

    @Autowired
    private MockMvc mockMvc;

    private String paginaDeError(int estado) throws Exception {
        // Como un navegador: pide HTML (sin esto Spring responde el error en JSON).
        return mockMvc.perform(get("/error").accept(org.springframework.http.MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, estado)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/admin/rutas"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    void unServicioCaidoMuestraElMensajeAmigable() throws Exception {
        String html = paginaDeError(500);

        assertThat(html).contains("Algo salió mal de nuestro lado")
                .contains("Reintentar")
                .contains("Ir al inicio")
                .doesNotContain("Exception");
    }

    @Test
    void unaPaginaInexistenteLoDiceClaramente() throws Exception {
        String html = paginaDeError(404);

        assertThat(html).contains("No encontramos esta página").doesNotContain("Reintentar");
    }
}
