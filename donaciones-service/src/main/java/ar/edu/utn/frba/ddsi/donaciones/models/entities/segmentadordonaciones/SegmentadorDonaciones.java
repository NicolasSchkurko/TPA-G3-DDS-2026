package ar.edu.utn.frba.ddsi.donaciones.models.entities.segmentadordonaciones;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.Bien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.BienConEstado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.BienPerecedero;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.SubcategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;

import java.time.LocalDate;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;


public class SegmentadorDonaciones {

    // Métodos de instancia, no static. Eran estáticos desde el commit de7f0214 (19/05), cuando existía un main
    // de demostración que los llamaba sin instanciar; ese main ya no existe.

    /** La fecha de entrega NO se setea al crear: se asigna recién cuando la donación se entrega
     * (Donacion.actualizarEstado al pasar a ENTREGADO). */
    public List<Donacion> segmentar(Donante donante, List<Bien> bienesRecibidos, LocalDate fechaEntrega,
                                    Estado estadoInicial) {
        Map<String, List<Bien>> grupos = new HashMap<>();

        // Agrupa los bienes bajo la misma clave de segmentación.
        for (Bien bien : bienesRecibidos) {
            grupos.computeIfAbsent(generarClaveSegmentacion(bien), k -> new ArrayList<>()).add(bien);
        }

        List<Donacion> donacionesSegmentadas = new ArrayList<>();

        for (List<Bien> bienesDelGrupo : grupos.values()) {
            Donacion nuevaDonacion = crearDonacion(donante, bienesDelGrupo, fechaEntrega, estadoInicial);
            donacionesSegmentadas.add(nuevaDonacion);
        }

        return donacionesSegmentadas;
    }

    private String generarClaveSegmentacion(Bien bien) {
        // La unidad entra en la key: dos bienes de la misma subcategoría con distinta unidad no pueden sumarse
        // (kilos no son litros), y logística guarda UN par cantidad+unidad por donación.
        String clave = bien.getSubcategoria().getNombre();

        if (bien.getUnidadUtilizada() != null) {
            clave = clave + "-" + bien.getUnidadUtilizada().name();
        }

        if (bien instanceof BienPerecedero perecedero) {
            clave = clave + "-" + perecedero.getFechaVencimiento().toString();
        }

        if (bien instanceof BienConEstado conEstado) {
            clave = clave + "-" + (conEstado.isUsado() ? "USADO" : "NUEVO");
        }
        return clave;
    }

    private Donacion crearDonacion(Donante donante, List<Bien> bienesDelGrupo, LocalDate fechaEntrega,
                                   Estado estadoInicial) {
        SubcategoriaBien sub = bienesDelGrupo.get(0).getSubcategoria();

        return new Donacion(
            donante,
            null,
            "Donación recibida: " + sub.getNombre(),
            bienesDelGrupo,
            estadoInicial,
            sub,
            null
        );
    }
}
