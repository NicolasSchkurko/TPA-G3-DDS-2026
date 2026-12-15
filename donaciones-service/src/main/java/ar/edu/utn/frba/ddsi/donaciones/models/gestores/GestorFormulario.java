package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.formulario.DonacionFacade;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.formulario.Formulario;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.segmentadordonaciones.SegmentadorDonaciones;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class GestorFormulario {

    // Lógica de Negocio

    /** Toma un formulario ya creado y ejecuta la segmentación a través de la Fachada. Devuelve las Donaciones
     * segmentadas, pero NO altera el formulario original. */
    public List<Donacion> procesarFormulario(Formulario formulario, Estado estadoInicial) {
        DonacionFacade donacionFacade = new DonacionFacade(
            new SegmentadorDonaciones()
        );

        // Ejecutamos la segmentación y devolvemos el resultado
        return donacionFacade.crearDonaciones(formulario, estadoInicial);
    }
}