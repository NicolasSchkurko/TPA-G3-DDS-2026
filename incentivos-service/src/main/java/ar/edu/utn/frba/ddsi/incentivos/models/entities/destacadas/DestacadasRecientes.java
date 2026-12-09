package ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.Actividad.ImpactoDonacion;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Últimas entregas, sin exigir que hayan completado una misión. */
@Component
public class DestacadasRecientes implements EstrategiaDestacadas {

    public static final String NOMBRE = "recientes";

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
                Sort.Order.desc("fechaEntrega"),
                Sort.Order.desc("idDonacion"));
    }
}
