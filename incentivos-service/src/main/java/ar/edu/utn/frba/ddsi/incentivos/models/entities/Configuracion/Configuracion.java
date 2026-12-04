package ar.edu.utn.frba.ddsi.incentivos.models.entities.Configuracion;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Overrides de configuracion administrables desde el front. Si una clave no tiene fila,
 * rige el default de {@code ConfiguracionService} (que a su vez sale del .env/properties).
 */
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
