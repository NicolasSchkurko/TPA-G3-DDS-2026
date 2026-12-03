package ar.edu.utn.frba.ddsi.logisticas.models.entities.ItemEntrega;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.Entidad.Entidad;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.EventoLogistica.EventoLogistica;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "item_entrega")
@Getter
@Setter
@NoArgsConstructor
public class ItemEntrega {
    @Id
    @Field(name = "id_donacion")
    private UUID idDonacion;

    @Version
    private Long version;

    @Field(name = "cantidad")
    private Integer cantidad;

    private UnidadDeMedida unidad;

    // findByEstado() lo usa obtenerEntregasNoRecibidas(); sin índice es un COLLSCAN.
    @Indexed
    @Field(name = "estado")
    private EstadoEntrega estado;

    @Field(name = "fecha_cambio_estado")
    private LocalDateTime fechaCambioEstado;

    @Field(name = "foto_comprobante")
    private String fotoComprobante; // URL de la foto cargada por el chofer al cerrar la entrega

    @Field(name = "foto_recepcion")
    private String fotoRecepcion; // URL de la foto cargada por la entidad al confirmar recepción

    private Entidad entidadDestino;

    private List<EventoLogistica> eventos = new ArrayList<>();

    public ItemEntrega(UUID idDonacion, Integer cantidad, UnidadDeMedida unidad, Entidad entidadDestino) {
        this.idDonacion = idDonacion;
        this.cantidad = cantidad;
        this.unidad = unidad;
        this.entidadDestino = entidadDestino;
        this.estado = EstadoEntrega.PENDIENTE;
        this.fechaCambioEstado = LocalDateTime.now();
        this.eventos = new ArrayList<>();
    }

    // Peso y volumen no se guardan, se calculan siempre a partir de cantidad+unidad.
    public Double getPesoEstimadoKg() {
        return unidad.calcularPesoKg(cantidad);
    }

    public Double getVolumenEstimadoM3() {
        return unidad.calcularVolumenM3(cantidad);
    }
}
