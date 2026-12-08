package ar.edu.utn.frba.ddsi.donaciones.models.entities.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Outbox durable de publicaciones a RabbitMQ (logística y notificaciones).
 *
 * <p>La fila se guarda en la misma transacción que el cambio de negocio; el gestor la
 * reclama con un lease, la publica y la borra al confirmar. Si el broker está caído,
 * la fila queda pendiente y se reintenta con backoff: el evento no se pierde.
 */
@Entity
@Table(name = "publicacion_pendiente", indexes = {
    @Index(name = "idx_publicacion_pendiente_reintento",
        columnList = "proximo_intento, lease_hasta")
})
@Getter
@NoArgsConstructor
public class PublicacionPendiente {

    @Id
    private UUID id = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TipoPublicacion tipo;

    /** Donación, usuario o lo que identifique el agregado; puede ser null. */
    private UUID idAgregado;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payloadJson;

    @Column(nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(nullable = false)
    private LocalDateTime proximoIntento;

    private LocalDateTime leaseHasta;

    @Column(nullable = false)
    private int intentos;

    @Column(length = 2000)
    private String ultimoError;

    public PublicacionPendiente(TipoPublicacion tipo, UUID idAgregado,
                                String payloadJson, LocalDateTime ahora) {
        this.tipo = tipo;
        this.idAgregado = idAgregado;
        this.payloadJson = payloadJson;
        this.fechaCreacion = ahora;
        this.proximoIntento = ahora;
    }

    public void reclamarHasta(LocalDateTime vencimiento) {
        this.leaseHasta = vencimiento;
        this.intentos++;
    }

    public void reintentarEn(LocalDateTime proximoIntento, String error) {
        this.proximoIntento = proximoIntento;
        this.leaseHasta = null;
        this.ultimoError = error == null ? null : error.substring(0, Math.min(error.length(), 2000));
    }
}
