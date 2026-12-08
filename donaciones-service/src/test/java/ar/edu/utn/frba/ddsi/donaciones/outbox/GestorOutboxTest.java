package ar.edu.utn.frba.ddsi.donaciones.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.messaging.NotificacionRabbitPublisher;
import ar.edu.utn.frba.ddsi.donaciones.messaging.ProductorLogistica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.PublicacionPendiente;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox.TipoPublicacion;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorOutbox;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDePublicacionesPendientes;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import org.springframework.transaction.PlatformTransactionManager;

@DisplayName("Outbox de publicaciones a RabbitMQ (logística y notificaciones)")
class GestorOutboxTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("encolar persiste la fila con tipo, agregado y payload")
    void encolarPersisteLaFila() throws Exception {
        RepositorioDePublicacionesPendientes repo = mock(RepositorioDePublicacionesPendientes.class);
        UUID donacionId = UUID.randomUUID();
        EntregaDTO entrega = new EntregaDTO(List.of(donacionId), List.of(), null);

        UUID id = gestorCon(repo).encolar(TipoPublicacion.LOGISTICA_ENTREGA, donacionId, entrega);

        ArgumentCaptor<PublicacionPendiente> captor = ArgumentCaptor.forClass(PublicacionPendiente.class);
        verify(repo).save(captor.capture());
        PublicacionPendiente pendiente = captor.getValue();
        assertEquals(id, pendiente.getId());
        assertEquals(TipoPublicacion.LOGISTICA_ENTREGA, pendiente.getTipo());
        assertEquals(donacionId, pendiente.getIdAgregado());
        assertEquals(0, pendiente.getIntentos());
        assertTrue(pendiente.getPayloadJson().contains(donacionId.toString()));
    }

    @Test
    @DisplayName("si el broker acepta, la fila se borra")
    void procesarPendientesConfirmaElEnvio() throws Exception {
        RepositorioDePublicacionesPendientes repo = mock(RepositorioDePublicacionesPendientes.class);
        ProductorLogistica productor = mock(ProductorLogistica.class);
        PublicacionPendiente pendiente = pendienteLogistica();
        when(repo.buscarDisponibles(any(), any())).thenReturn(List.of(pendiente), List.of());

        gestorCon(repo, productor).procesarPendientes();

        verify(productor).publicarDonacionAsignada(any(EntregaDTO.class));
        verify(repo).deleteById(pendiente.getId());
    }

    @Test
    @DisplayName("si el broker falla, la fila queda y se reprograma con backoff")
    void procesarPendientesReintentaCuandoFalla() throws Exception {
        RepositorioDePublicacionesPendientes repo = mock(RepositorioDePublicacionesPendientes.class);
        ProductorLogistica productor = mock(ProductorLogistica.class);
        PublicacionPendiente pendiente = pendienteLogistica();
        LocalDateTime antes = pendiente.getProximoIntento();
        when(repo.buscarDisponibles(any(), any())).thenReturn(List.of(pendiente), List.of());
        when(repo.findById(pendiente.getId())).thenReturn(Optional.of(pendiente));
        doThrow(new AmqpException("broker caído"))
                .when(productor).publicarDonacionAsignada(any());

        gestorCon(repo, productor).procesarPendientes();

        verify(repo, never()).deleteById(any());
        assertEquals(1, pendiente.getIntentos());
        assertNull(pendiente.getLeaseHasta());
        assertTrue(pendiente.getProximoIntento().isAfter(antes));
        assertEquals("broker caído", pendiente.getUltimoError());
    }

    @Test
    @DisplayName("las notificaciones también viajan por la outbox")
    void procesarPendientesPublicaNotificaciones() throws Exception {
        RepositorioDePublicacionesPendientes repo = mock(RepositorioDePublicacionesPendientes.class);
        NotificacionRabbitPublisher publisher = mock(NotificacionRabbitPublisher.class);
        NotificacionDTO dto = new NotificacionDTO(
                "email", "persona@example.com", "cuerpo", "asunto");
        PublicacionPendiente pendiente = new PublicacionPendiente(
                TipoPublicacion.NOTIFICACION, null, mapper.writeValueAsString(dto), LocalDateTime.now());
        when(repo.buscarDisponibles(any(), any())).thenReturn(List.of(pendiente), List.of());

        gestorCon(repo, mock(ProductorLogistica.class), publisher).procesarPendientes();

        ArgumentCaptor<NotificacionDTO> captor = ArgumentCaptor.forClass(NotificacionDTO.class);
        verify(publisher).publicar(captor.capture());
        assertEquals(dto.getIdSolicitud(), captor.getValue().getIdSolicitud());
        verify(repo).deleteById(pendiente.getId());
    }

    @Test
    @DisplayName("el intento inmediato confirma la fila si el broker responde")
    void intentarAhoraConfirma() throws Exception {
        RepositorioDePublicacionesPendientes repo = mock(RepositorioDePublicacionesPendientes.class);
        ProductorLogistica productor = mock(ProductorLogistica.class);
        PublicacionPendiente pendiente = pendienteLogistica();
        when(repo.buscarPorIdDisponible(any(), any())).thenReturn(Optional.of(pendiente));

        gestorCon(repo, productor).intentarAhora(pendiente.getId());

        verify(productor).publicarDonacionAsignada(any(EntregaDTO.class));
        verify(repo).deleteById(pendiente.getId());
    }

    private PublicacionPendiente pendienteLogistica() throws Exception {
        EntregaDTO entrega = new EntregaDTO(List.of(UUID.randomUUID()), List.of(), null);
        return new PublicacionPendiente(TipoPublicacion.LOGISTICA_ENTREGA,
                UUID.randomUUID(), mapper.writeValueAsString(entrega), LocalDateTime.now());
    }

    private GestorOutbox gestorCon(RepositorioDePublicacionesPendientes repo) {
        return gestorCon(repo, mock(ProductorLogistica.class), mock(NotificacionRabbitPublisher.class));
    }

    private GestorOutbox gestorCon(RepositorioDePublicacionesPendientes repo,
                                   ProductorLogistica productor) {
        return gestorCon(repo, productor, mock(NotificacionRabbitPublisher.class));
    }

    private GestorOutbox gestorCon(RepositorioDePublicacionesPendientes repo,
                                   ProductorLogistica productor,
                                   NotificacionRabbitPublisher publisher) {
        return new GestorOutbox(repo, productor, publisher, mapper,
                mock(PlatformTransactionManager.class));
    }
}
