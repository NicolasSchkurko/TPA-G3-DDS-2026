package ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.operacion.operaciones;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.operacion.Operacion;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.operacion.ProgresoDelDonante;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.Entity;
import java.util.Objects;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Cuenta las donaciones cuyo atributo coincide con el valor esperado. Se guarda como JsonNode porque así
 * llega del JSON del admin. */
@Getter
@Entity
@NoArgsConstructor
public class CantidadCoincidencias extends Operacion {
    @JdbcTypeCode(SqlTypes.JSON)
    private JsonNode valorEsperado;

    public CantidadCoincidencias(
            Integer progresoObjetivo,
            JsonNode valorEsperado
    ) {
        super(progresoObjetivo);
        this.valorEsperado = valorEsperado;
    }

    /** Cambia el valor esperado. Lo usa la migración del catálogo base al corregir una regla sembrada. */
    public void actualizarValorEsperado(JsonNode nuevoValor) {
        this.valorEsperado = nuevoValor;
    }

    /** Una donación cuenta si su atributo iguala al esperado, sin mayúsculas ni espacios. no se usa: solo mira
     * la donación actual. */
    @Override
    public boolean calcularProgreso(Object valorAtributo, ProgresoDelDonante donante) {
        if (valorEsperado == null || valorAtributo == null) {
            return false;
        }
        return valorEsperado.asText().equalsIgnoreCase(valorAtributo.toString().trim());
    }

    /** valorEsperado sí se compara: cambiarlo cambia qué donaciones cuentan. El equals de JsonNode compara la
     * estructura. */
    @Override
    public boolean esEquivalenteA(Operacion otra) {
        return super.esEquivalenteA(otra)
               && otra instanceof CantidadCoincidencias otraCoincidencias
               && Objects.equals(valorEsperado, otraCoincidencias.valorEsperado);
    }
}
