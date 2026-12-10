package ar.edu.utn.frba.ddsi.donaciones.dto.logistica.entrega;

import ar.edu.utn.frba.ddsi.donaciones.dto.direccion.DireccionDTO;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
public class EntregaDTO {
    private BienesDTO donacionResumen; //peso de cada bien
    private DireccionDTO entidadBeneficiaria; //quiza solo direccion

    public EntregaDTO(List<UUID> idsDonaciones, List<BienDTO> bienes, DireccionDTO entidadBeneficiaria) {
        this.donacionResumen = new BienesDTO(idsDonaciones, bienes);
        this.entidadBeneficiaria = entidadBeneficiaria;
    }
}
