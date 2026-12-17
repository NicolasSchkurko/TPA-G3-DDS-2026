package ar.edu.utn.frba.ddsi.logisticas.messaging;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioEventoLogistica;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Infraestructura de publicación de eventos: persiste el evento en la bitácora y lo publica en el
 * broker recién cuando la transacción commitea. No decide transiciones ni arma eventos.
 */
@Component
public class PublicadorEventosLogistica {

    private static final Logger log = LoggerFactory.getLogger(PublicadorEventosLogistica.class);

    private final RepositorioEventoLogistica repoEventos;
    private final ProductorEventosLogistica productorEventos;

    public PublicadorEventosLogistica(RepositorioEventoLogistica repoEventos,
                                      ProductorEventosLogistica productorEventos) {
        this.repoEventos = repoEventos;
        this.productorEventos = productorEventos;
    }

    public void publicar(EventoLogistica evento) {
        repoEventos.save(evento);
        publicarAlCommit(evento);
    }

    private void publicarAlCommit(EventoLogistica evento) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publicarProtegido(evento);
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publicarProtegido(evento);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    log.warn("Transacción sin commit: el evento {} no se publica", evento.getTipoEvento());
                }
            }
        });
    }

    private void publicarProtegido(EventoLogistica evento) {
        try {
            productorEventos.publicar(evento);
        } catch (RuntimeException e) {
            log.error("No se pudo publicar el evento {} ({}); queda persistido en evento_logistica",
                    evento.getTipoEvento(), evento.getId(), e);
        }
    }
}
