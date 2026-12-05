package ar.edu.utn.frba.ddsi.donaciones.models.entities.Necesidades;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.Donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.Donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.Bienes.SubcategoriaBien;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import java.util.ArrayList;
import java.util.List;

@Entity
@Inheritance(strategy = InheritanceType.JOINED)
@Getter
@Setter
public abstract class Necesidad {

    @Id
    private UUID id = UUID.randomUUID(); // Identificador único autogenerado

    @Column(nullable = false)
    private boolean activa = true;

    @ManyToOne
    @JoinColumn(name = "subcategoria_id")
    SubcategoriaBien subcategoria;

    // Lado inverso: el dueño de la relación es Donacion.necesidad (@JoinColumn necesidad_id).
    // Sin cascade acá: registrar/quitar una Donacion de esta lista no debe alterar su ciclo de vida.
    @OneToMany(mappedBy = "necesidad")
    @BatchSize(size = 50)
    List<Donacion> donaciones = new ArrayList<>();

    String descripcion;
    Integer cantidadObjetivo;
    /** Unidad de medida declarada por la entidad (UNIDADES, KILOGRAMOS, LITROS). */
    private String unidadDeMedida;

    public Necesidad(SubcategoriaBien subcategoria, String descripcion, Integer cantidadObjetivo) {
        this.subcategoria = subcategoria;
        this.descripcion = descripcion;
        this.cantidadObjetivo = cantidadObjetivo;
        this.donaciones = new ArrayList<>();
        this.activa = true;
    }

    protected Necesidad() {
        // Constructor requerido por JPA/Hibernate.
    }

    public void registrarDonacionAsignada(Donacion donacion) {
        this.donaciones.add(donacion);
        donacion.setNecesidad(this);
    }

    public Integer cantidadRecibida() {
        return donaciones.stream()
                         .filter(d -> d.getEstado() == Estado.ENTREGADO) // Solo se suma lo que ya llegó
                         .mapToInt(Donacion::sumaCantidadBienes)
                         .sum();
    }

    // Misma noción de "cuánto falta" que usa estaSatisfecha(): por defecto, contra el
    // histórico. NecesidadRecurrente la redefine contra cantidadRecibidaEnPeriodo(), para que
    // CompatibilidadSemantica no la mida contra una columna distinta de la que decide
    // esCompatibleCon().
    public Integer cantidadFaltante() {
        return cantidadObjetivo - cantidadRecibida();
    }

    public abstract boolean estaSatisfecha();

    /**
     * Indica si la necesidad debe cerrarse (activa = false) al quedar satisfecha.
     * Las extraordinarias se cumplen una sola vez; las recurrentes siguen vigentes
     * para el próximo período aunque hayan alcanzado el objetivo del período actual.
     */
    public boolean seCierraAlSatisfacerse() {
        return false;
    }

    public boolean esCompatibleCon(Donacion donacion) {
        return this.activa && !this.estaSatisfecha() && this.subcategoria != null && donacion != null && donacion.getSubcategoria() != null && this.subcategoria.getNombre().equals(donacion.getSubcategoria().getNombre());
    }

    /**
     * Variante para matchmaking: usa la cantidad ya precomputada por necesidad en vez de
     * navegar la colección de donaciones.
     */
    public boolean esCompatibleCon(Donacion donacion, int cantidadRecibidaVigente) {
        return this.activa
            && this.cantidadObjetivo != null
            && cantidadRecibidaVigente < this.cantidadObjetivo
            && this.subcategoria != null
            && donacion != null
            && donacion.getSubcategoria() != null
            && this.subcategoria.getNombre().equals(donacion.getSubcategoria().getNombre());
    }

    /** Cantidad faltante contra la cantidad precomputada (misma ventana que esCompatibleCon). */
    public Integer cantidadFaltante(int cantidadRecibidaVigente) {
        return this.cantidadObjetivo - cantidadRecibidaVigente;
    }
}
