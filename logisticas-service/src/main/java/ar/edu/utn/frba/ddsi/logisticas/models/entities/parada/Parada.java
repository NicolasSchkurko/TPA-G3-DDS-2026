package ar.edu.utn.frba.ddsi.logisticas.models.entities.parada;

import ar.edu.utn.frba.ddsi.logisticas.models.entities.entidad.Entidad;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.direccion.Direccion;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

@Document(collection = "parada")
@Getter
@Setter
@NoArgsConstructor
public class Parada {
    @Id
    @Field(name = "id_parada")
    private UUID idParada;

    @Version
    private Long version;

    private Direccion direccion;

    private Entidad entidadDestino;

    private List<ItemEntrega> items = new ArrayList<>();

    // Se crea siempre a partir de un primer itm y su dirección
    public Parada(ItemEntrega primerItem) {
        this.idParada = UUID.randomUUID();
        Entidad entidad = primerItem.getEntidadDestino();
        this.entidadDestino = entidad;
        this.direccion = entidad.getDireccionDestino();
        this.agregarItem(primerItem);
    }

    public void agregarItem(ItemEntrega item) {
        items.add(item);
    }
}