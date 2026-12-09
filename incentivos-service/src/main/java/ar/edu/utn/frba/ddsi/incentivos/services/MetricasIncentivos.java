package ar.edu.utn.frba.ddsi.incentivos.services;

import ar.edu.utn.frba.ddsi.incentivos.models.events.CategoriaNuevaPublicar;
import ar.edu.utn.frba.ddsi.incentivos.models.events.MisionCambiada;
import ar.edu.utn.frba.ddsi.incentivos.models.events.MisionCompletada;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Contadores de negocio del servicio. */
@Component
public class MetricasIncentivos {

    private final Counter misionesCompletadas;
    private final Counter misionesAsignadas;
    private final Counter categoriasAlcanzadas;

    public MetricasIncentivos(MeterRegistry metricas) {
        this.misionesCompletadas = Counter.builder("tpa.misiones.completadas")
                .description("Misiones completadas con insignia nueva otorgada")
                .register(metricas);
        this.misionesAsignadas = Counter.builder("tpa.misiones.asignadas")
                .description("Misiones nuevas entregadas a un donante")
                .register(metricas);
        this.categoriasAlcanzadas = Counter.builder("tpa.categorias.alcanzadas")
                .description("Donantes que avanzaron de categoria")
                .register(metricas);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void contarMisionCompletada(MisionCompletada evento) {
        misionesCompletadas.increment();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void contarMisionAsignada(MisionCambiada evento) {
        misionesAsignadas.increment();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void contarCategoriaAlcanzada(CategoriaNuevaPublicar evento) {
        categoriasAlcanzadas.increment();
    }
}
