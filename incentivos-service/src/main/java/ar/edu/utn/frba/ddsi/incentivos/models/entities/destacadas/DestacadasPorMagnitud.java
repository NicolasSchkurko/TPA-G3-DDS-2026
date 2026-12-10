package ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.actividad.ImpactoDonacion;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Destaca las entregas más grandes: mayor cantidad de bienes primero. */
@Component
public class DestacadasPorMagnitud implements EstrategiaDestacadas {

    public static final String NOMBRE = "magnitud";

    @Override
    public String nombre() {
        return NOMBRE;
    }

    @Override
    public Specification<ImpactoDonacion> filtro() {
        return (donacion, consulta, cb) -> cb.and(
                cb.equal(donacion.get("estado"), "ENTREGADA"),
                cb.isNotNull(donacion.get("fechaEntrega")));
    }

    @Override
    public Sort orden() {
        return Sort.by(
                Sort.Order.desc("cantidadBienes"),
                Sort.Order.desc("fechaEntrega"),
                Sort.Order.desc("idDonacion"));
    }
}
