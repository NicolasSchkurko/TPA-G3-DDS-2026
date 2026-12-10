package ar.edu.utn.frba.ddsi.logisticas.models.entities.configuracion;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/** Override de configuracion operativa; sin documento rige el default del .env/properties. */
@Document(collection = "configuracion")
public class Configuracion {

    @Id
    private String clave;

    private String valor;

    private Instant actualizadoEn;

    public String getClave() {
        return clave;
    }

    public void setClave(String clave) {
        this.clave = clave;
    }

    public String getValor() {
        return valor;
    }

    public void setValor(String valor) {
        this.valor = valor;
    }

    public Instant getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(Instant actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }
}
