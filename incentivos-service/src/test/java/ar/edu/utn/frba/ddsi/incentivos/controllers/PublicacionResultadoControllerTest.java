package ar.edu.utn.frba.ddsi.incentivos.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ar.edu.utn.frba.ddsi.incentivos.clients.N8nClient;
import ar.edu.utn.frba.ddsi.incentivos.services.PublicacionesN8nService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class PublicacionResultadoControllerTest {

    @Mock
    private PublicacionesN8nService publicaciones;

    @Mock
    private N8nClient n8nClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PublicacionResultadoController(publicaciones, n8nClient))
                .build();
    }

    @Test
    @DisplayName("con éxito actualiza la imagen de la insignia y confirma la publicación")
    void confirmaConImagen() throws Exception {
        UUID id = UUID.randomUUID();
        UUID idInsignia = UUID.randomUUID();
        when(publicaciones.insigniaDe(id)).thenReturn(Optional.of(idInsignia));

        mockMvc.perform(post("/api/publicaciones/{id}/resultado", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exito": true, "urlImagen": "https://cdn.test/insignia.webp"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        verify(n8nClient).actualizarImagenInsignia(
                idInsignia, "https://cdn.test/insignia.webp");
        verify(publicaciones).confirmar(id);
    }

    @Test
    @DisplayName("con fallo reportado agenda el reintento sin tocar la insignia")
    void agendaReintentoConError() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(post("/api/publicaciones/{id}/resultado", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exito": false, "error": "AI Horde caído"}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.ok").value(false));

        verify(publicaciones).reintentar(eq(id), any(), contains("AI Horde caído"));
        verify(publicaciones, never()).confirmar(id);
        verify(n8nClient, never()).actualizarImagenInsignia(any(), any());
    }

    @Test
    @DisplayName("sin urlImagen aunque diga éxito, se trata como fallo")
    void exitoSinImagenAgendaReintento() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(post("/api/publicaciones/{id}/resultado", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exito": true}
                                """))
                .andExpect(status().isAccepted());

        verify(publicaciones).reintentar(eq(id), any(),
                contains("n8n reportó un fallo sin detalle"));
        verify(publicaciones, never()).confirmar(id);
    }
}
