package ar.edu.utn.frba.ddsi.incentivos.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ar.edu.utn.frba.ddsi.incentivos.models.events.CategoriaNuevaPublicar;
import ar.edu.utn.frba.ddsi.incentivos.models.events.MisionCambiada;
import ar.edu.utn.frba.ddsi.incentivos.models.events.MisionCompletada;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Method;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Los contadores de incentivos no cuelgan de un service sino de los eventos de dominio que
 * ya publicaba {@code Perfil}. Esto evitó tocar {@code PerfilService} (y sus ~10 sitios de
 * construcción en tests) y, sobre todo, la entidad JPA donde se otorga la insignia.
 *
 * <p>Lo que estos tests protegen no es el {@code .increment()} —eso es una línea— sino la
 * fase {@code AFTER_COMMIT}: si alguien la cambia a {@code BEFORE_COMMIT} o la reemplaza por
 * un {@code @EventListener} común, las misiones de transacciones que después hacen rollback
 * se cuentan igual y la métrica queda inflada sin que falle nada.
 */
@DisplayName("MetricasIncentivos")
class MetricasIncentivosTest {

    private SimpleMeterRegistry metricas;
    private MetricasIncentivos contadores;

    @BeforeEach
    void setUp() {
        metricas = new SimpleMeterRegistry();
        contadores = new MetricasIncentivos(metricas);
    }

    private double contador(String nombre) {
        return metricas.counter(nombre).count();
    }

    @Test
    @DisplayName("Una misión completada suma a tpa.misiones.completadas")
    void misionCompletadaCuenta() {
        contadores.contarMisionCompletada(misionCompletada());
        contadores.contarMisionCompletada(misionCompletada());

        assertEquals(2.0, contador("tpa.misiones.completadas"));
        assertEquals(0.0, contador("tpa.misiones.asignadas"));
        assertEquals(0.0, contador("tpa.categorias.alcanzadas"));
    }

    @Test
    @DisplayName("Una misión nueva asignada suma a tpa.misiones.asignadas")
    void misionAsignadaCuenta() {
        contadores.contarMisionAsignada(new MisionCambiada(
                "Primeros pasos", "Bronce", "ana", UUID.randomUUID(), "Donante frecuente"));

        assertEquals(1.0, contador("tpa.misiones.asignadas"));
        assertEquals(0.0, contador("tpa.misiones.completadas"));
    }

    @Test
    @DisplayName("Un avance de categoría suma a tpa.categorias.alcanzadas")
    void categoriaAlcanzadaCuenta() {
        contadores.contarCategoriaAlcanzada(new CategoriaNuevaPublicar(
                "Bronce", "Plata", "ana", UUID.randomUUID()));

        assertEquals(1.0, contador("tpa.categorias.alcanzadas"));
        assertEquals(0.0, contador("tpa.misiones.completadas"));
    }

    @Test
    @DisplayName("Los contadores se registran en el constructor, antes de recibir cualquier evento")
    void losContadoresExistenAunqueNoHayaEventos() {
        // Un Counter que recién aparece cuando ocurre el primer evento le da a Prometheus
        // una serie ausente, no un cero: los paneles quedan vacíos en vez de mostrar 0 y
        // rate() no tiene con qué comparar al reiniciar el servicio.
        assertNotNull(metricas.find("tpa.misiones.completadas").counter());
        assertNotNull(metricas.find("tpa.misiones.asignadas").counter());
        assertNotNull(metricas.find("tpa.categorias.alcanzadas").counter());
    }

    @Test
    @DisplayName("Las tres metricas son sin tags: no hay IDs de usuario que exploten la cardinalidad")
    void ningunContadorLlevaTags() {
        contadores.contarMisionCompletada(misionCompletada());

        assertTrue(metricas.getMeters().stream()
                        .filter(m -> m.getId().getName().startsWith("tpa."))
                        .allMatch(m -> m.getId().getTags().isEmpty()),
                "un tag con el idUsuario o el nombre de la misión crearía una serie por donante");
    }

    @Test
    @DisplayName("Los tres handlers escuchan en AFTER_COMMIT: una transacción con rollback no cuenta")
    void losHandlersEscuchanDespuesDelCommit() throws Exception {
        assertAfterCommit("contarMisionCompletada", MisionCompletada.class);
        assertAfterCommit("contarMisionAsignada", MisionCambiada.class);
        assertAfterCommit("contarCategoriaAlcanzada", CategoriaNuevaPublicar.class);
    }

    private static void assertAfterCommit(String metodo, Class<?> tipoEvento) throws Exception {
        Method handler = MetricasIncentivos.class.getMethod(metodo, tipoEvento);
        TransactionalEventListener anotacion =
                handler.getAnnotation(TransactionalEventListener.class);

        assertNotNull(anotacion,
                metodo + " tiene que ser @TransactionalEventListener y no @EventListener: "
                        + "si no, cuenta trabajo que la transacción todavía puede deshacer");
        assertEquals(TransactionPhase.AFTER_COMMIT, anotacion.phase(),
                metodo + " tiene que contar recién cuando el commit ya pasó");
    }

    private static MisionCompletada misionCompletada() {
        return new MisionCompletada("Primeros pasos", "Bronce",
                UUID.randomUUID(), "ana", null);
    }
}
