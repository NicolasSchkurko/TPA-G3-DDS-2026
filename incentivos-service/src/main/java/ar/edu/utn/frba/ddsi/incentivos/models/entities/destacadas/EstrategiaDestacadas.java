package ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.actividad.ImpactoDonacion;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/**
 * Criterio de selección de las donaciones que se publican como destacadas en el landing.
 * La estrategia define el filtro y el orden; el servicio los ejecuta contra el repositorio.
 * Toda implementación filtra {@code estado = 'ENTREGADA'}: una donación que todavía no llegó
 * a la entidad beneficiaria no puede destacarse.
 */
public interface EstrategiaDestacadas {

    /** Nombre con el que se pide la estrategia por property o query param. */
    String nombre();

    /** Condiciones que debe cumplir una donación para ser destacada. */
    Specification<ImpactoDonacion> filtro();

    /** Orden con el que se eligen las primeras donaciones que cumplen el filtro. */
    Sort orden();
}
