package ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoDeMensaje;
import jakarta.persistence.Entity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Whatsapp extends MedioDeContacto {
    private String numeroDeTelefono;

    public Whatsapp(String numTelefono, List<TipoDeMensaje> tiposDeMensajeProhibidos) {
        super(tiposDeMensajeProhibidos);
        this.numeroDeTelefono = numTelefono;
    }

    public Whatsapp(String numTelefono) {
        super();
        this.numeroDeTelefono = numTelefono;
    }

    @Override
    public String getValor() {
        return numeroDeTelefono;
    }

    @Override
    public String getTipo() {
        return "WHATSAPP";
    }

}
