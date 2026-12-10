package ar.edu.utn.frba.ddsi.donaciones.models.entities.configuracion;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Override de configuracion operativa; sin fila rige el default del .env/properties. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "configuracion")
public class Configuracion {

    @Id
    private String clave;

    private String valor;

    private LocalDateTime actualizadoEn;
}
