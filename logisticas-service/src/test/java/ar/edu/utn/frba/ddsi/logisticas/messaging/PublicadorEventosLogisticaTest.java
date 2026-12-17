package ar.edu.utn.frba.ddsi.logisticas.messaging;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioEventoLogistica;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.amqp.AmqpException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("PublicadorEventosLogistica: persiste y publica recién al commitear")
class PublicadorEventosLogisticaTest {

    private static final UUID ID_DONACION =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock private RepositorioEventoLogistica repoEventos;
    @Mock private ProductorEventosLogistica productorEventos;

    private PublicadorEventosLogistica publicador() {
        return new PublicadorEventosLogistica(repoEventos, productorEventos);
    }

    private static EventoLogistica evento(String tipo) {
        return new EventoLogistica(tipo, ID_DONACION.toString(), LocalDateTime.now(), null);
    }

    @AfterEach
    void sinTransaccionAbierta() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /** Dispara lo que Spring dispararía al commitear, sin levantar un contexto. */
    private static void commitear() {
        for (TransactionSynchronization sincronizacion
                : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCommit();
            sincronizacion.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        }
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("Sin transacción abierta persiste y publica en el momento")
    void sinTransaccionPublicaEnElMomento() {
        EventoLogistica evento = evento("ENTREGA_CONFIRMADA");

        publicador().publicar(evento);

        verify(repoEventos).save(evento);
        verify(productorEventos, times(1)).publicar(evento);
    }

    @Test
    @DisplayName("Con transacción abierta NO se publica hasta el commit")
    void noSePublicaAntesDelCommit() {
        EventoLogistica evento = evento("ENTREGA_CONFIRMADA");

        TransactionSynchronizationManager.initSynchronization();
        publicador().publicar(evento);

        // Guardado en la base: eso sí tiene que pasar ya, es la bitácora.
        verify(repoEventos).save(evento);
        // Pero todavía no salió al broker.
        verify(productorEventos, never()).publicar(any(EventoLogistica.class));

        commitear();

        verify(productorEventos, times(1)).publicar(evento);
    }

    @Test
    @DisplayName("Un rollback deja el evento sin publicar")
    void unRollbackNoPublica() {
        EventoLogistica evento = evento("ENTREGA_CONFIRMADA");

        TransactionSynchronizationManager.initSynchronization();
        publicador().publicar(evento);

        // Spring dispara afterCompletion(ROLLED_BACK) y NO despacha afterCommit.
        for (TransactionSynchronization sincronizacion
                : TransactionSynchronizationManager.getSynchronizations()) {
            sincronizacion.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
        TransactionSynchronizationManager.clearSynchronization();

        verify(repoEventos).save(evento);
        verify(productorEventos, never()).publicar(any(EventoLogistica.class));
    }

    @Test
    @DisplayName("Si el broker falla después del commit, la operación no se rompe")
    void unFalloDelBrokerTrasElCommitNoSePropaga() {
        // La transacción ya commiteó y el evento quedó guardado. Si la excepción del broker sale
        // de afterCommit, el controller responde 500 por un cambio que en la base sí ocurrió y el
        // reintento del cliente encuentra el estado ya avanzado.
        EventoLogistica evento = evento("ENTREGA_CONFIRMADA");

        TransactionSynchronizationManager.initSynchronization();
        publicador().publicar(evento);

        doThrow(new AmqpException("broker caido"))
                .when(productorEventos).publicar(any(EventoLogistica.class));

        assertThatCode(PublicadorEventosLogisticaTest::commitear).doesNotThrowAnyException();

        // Se intentó publicar y el evento quedó persistido para una republicación manual.
        verify(productorEventos).publicar(any(EventoLogistica.class));
        verify(repoEventos).save(any(EventoLogistica.class));
    }

    @Test
    @DisplayName("Publica el mismo evento que persistió")
    void publicaElMismoEventoQuePersistio() {
        EventoLogistica evento = evento("INICIO_RUTA");

        publicador().publicar(evento);

        ArgumentCaptor<EventoLogistica> persistido = ArgumentCaptor.forClass(EventoLogistica.class);
        ArgumentCaptor<EventoLogistica> enviado = ArgumentCaptor.forClass(EventoLogistica.class);
        verify(repoEventos).save(persistido.capture());
        verify(productorEventos).publicar(enviado.capture());

        assertThat(enviado.getValue().getTipoEvento()).isEqualTo("INICIO_RUTA");
        assertThat(enviado.getValue().getReferenciaId()).isEqualTo(ID_DONACION.toString());
        assertThat(enviado.getValue()).isSameAs(persistido.getValue());
    }
}
