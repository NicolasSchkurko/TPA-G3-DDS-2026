package ar.edu.utn.frba.ddsi.donaciones.models.entities.necesidades;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.SubcategoriaBien;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDate;

@Entity
@Getter
@Setter
public class NecesidadRecurrente extends Necesidad {
    private Integer plazoEnDias;

    public NecesidadRecurrente(SubcategoriaBien subcategoria, String descripcion, Integer cantidadObjetivo, Integer plazoEnDias) {
        super(subcategoria, descripcion, cantidadObjetivo);
        this.plazoEnDias = plazoEnDias;
    }

    protected NecesidadRecurrente() {
        // Constructor requerido por JPA/Hibernate.
    }

    @Override
    public boolean estaSatisfecha() {
        return this.cantidadRecibidaEnPeriodo() >= cantidadObjetivo;
    }

    @Override
    public Integer cantidadFaltante() {
        return cantidadObjetivo - cantidadRecibidaEnPeriodo();
    }

    public Integer cantidadRecibidaEnPeriodo() {
        LocalDate fechaLimite = LocalDate.now().minusDays(this.plazoEnDias);

        return this.getDonaciones().stream()
                .filter(donacion -> donacion.getEstado() == Estado.ENTREGADO)
                // Filtramos solo las donaciones cuya fecha de entrega sea posterior a la fecha límite
                .filter(donacion -> donacion.getFechaEntrega() != null && donacion.getFechaEntrega().isAfter(fechaLimite))
                .mapToInt(Donacion::sumaCantidadBienes)
                .sum();
    }

    @Override
    public String toString() {
        return "NecesidadRecurrente{subcategoria=" + subcategoria + ", descripcion=" + descripcion + ", cantidadObjetivo=" + cantidadObjetivo + ", plazoEnDias=" + plazoEnDias + '}';
    }
}
