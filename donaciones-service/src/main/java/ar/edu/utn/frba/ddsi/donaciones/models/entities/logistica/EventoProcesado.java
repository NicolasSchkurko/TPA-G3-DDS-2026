package ar.edu.utn.frba.ddsi.donaciones.models.entities.logistica;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/**
 * Deduplicación de eventos de logística (Punto 75): una fila por evento procesado.
 * Se inserta al inicio de la transacción; el rollback permite el reintento.
 */
@Entity
@Table(name = "eventos_logistica_procesados")
@Getter
@Setter
public class EventoProcesado {

    /**
     * Clave primaria: el id del evento de logística.
     *
     * @see ar.edu.utn.frba.ddsi.donaciones.dto.logistica.EventoLogisticaDTO
     */
    @Id
    @Column(name = "id_evento", nullable = false)
    private Long idEvento;

    /** Momento en que el evento quedó registrado como procesado. */
    @Column(name = "fecha_procesamiento")
    private LocalDateTime fechaProcesamiento;

    /** Constructor JPA (sin argumentos). */
    protected EventoProcesado() {
    }

    public EventoProcesado(Long idEvento, LocalDateTime fechaProcesamiento) {
        this.idEvento = idEvento;
        this.fechaProcesamiento = fechaProcesamiento;
    }
}
