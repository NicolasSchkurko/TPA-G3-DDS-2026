package ar.edu.utn.frba.ddsi.donaciones.dto.logistica.entrega;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/** Cómo viaja un bien en el mensaje de integración con logística. */
@Getter
@Setter
public class BienDTO {
    private Integer cantidad;
    private String unidadDeMedida;

    /** Para el mensaje de integración: solo cantidad y unidad; el resto lo llena logística. */
    public BienDTO(Integer cantidad, String unidadDeMedida) {
        this.cantidad = cantidad;
        this.unidadDeMedida = unidadDeMedida;
    }
}