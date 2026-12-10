package ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.formulario;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.segmentadordonaciones.SegmentadorDonaciones;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter

public class DonacionFacade {
    private SegmentadorDonaciones segmentador;

    public DonacionFacade(SegmentadorDonaciones segmentador){
        this.segmentador = segmentador;
    }

    public List<Donacion> crearDonaciones(Formulario formulario){
        // La fecha de realización del formulario es la fechaEntrega de cada donación
        // (punto 10 de PENDIENTES.md): sin ella el reporte a incentivos sale nulo.
        List<Donacion> donaciones = segmentador.segmentar(
                formulario.getDonante(), formulario.getDonaciones(), formulario.getFechaRealizacion());
        for (Donacion donacion : donaciones) {
            if (donacion.getEstado() == null) {
                donacion.actualizarEstado(Estado.EN_DEPOSITO, "Ingreso por segmentación de formulario");
            }
        }
        return donaciones;
    }
}
