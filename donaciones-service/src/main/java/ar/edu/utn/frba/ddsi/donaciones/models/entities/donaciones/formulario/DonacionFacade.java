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

    public DonacionFacade(SegmentadorDonaciones segmentador) {
        this.segmentador = segmentador;
    }

    public List<Donacion> crearDonaciones(Formulario formulario, Estado estadoInicial) {
        // La fecha de realización del formulario es la fechaEntrega de cada donación: sin ella el reporte a
        // incentivos sale nulo.
        return segmentador.segmentar(
                formulario.getDonante(), formulario.getDonaciones(), formulario.getFechaRealizacion(),
                estadoInicial);
    }
}
