package ar.edu.utn.frba.ddsi.incentivos.models.entities.Mision.Operacion;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.Mision.Operacion.ProgresoDelDonante;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Qué cuenta como progreso en una misión, según el tipo elegido al crearla. Jerarquía de Strategy
 * (CantidadCoincidencias, ValoresDistintos, SuperaCantidad) mapeada con SINGLE_TABLE. */
@Getter
@Entity
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@NoArgsConstructor
public abstract class Operacion {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID idOperacion;

    private Integer progresoObjetivo;

    protected Operacion(Integer progresoObjetivo) {
        this.progresoObjetivo = progresoObjetivo;
    }

    /** Si el donante ya cumplió lo que la operación pide. el avance del donante. Va en la firma, no guardado en
     * la operación, para no compartir estado entre donantes. */
    public boolean estaCompleta(Integer progresoActual, ProgresoDelDonante donante) {
        return progresoActual != null
               && progresoObjetivo != null
               && progresoActual >= progresoObjetivo;
    }

    /** Si esta donación cuenta para el progreso. La cantidad de puntos la suma ProgresoMision. el valor del
     * atributo que mira la misión, ya extraído. el avance de este donante. */
    public abstract boolean calcularProgreso(
            Object valorAtributo,
            ProgresoDelDonante donante
    );

    /** Si dos operaciones piden exactamente lo mismo: decide si al editar una misión el progreso acumulado sigue
     * siendo válido. Compara tipo y objetivo; cada subclase agrega sus parámetros. */
    public boolean esEquivalenteA(Operacion otra) {
        return otra != null
               && getClass().equals(otra.getClass())
               && Objects.equals(progresoObjetivo, otra.progresoObjetivo);
    }
}
