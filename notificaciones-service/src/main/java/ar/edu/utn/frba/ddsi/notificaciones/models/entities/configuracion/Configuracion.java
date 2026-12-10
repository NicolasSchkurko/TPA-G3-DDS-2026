package ar.edu.utn.frba.ddsi.notificaciones.models.entities.configuracion;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** Override de configuracion operativa; sin fila rige el default del .env/properties. */
@Entity
@Table(name = "configuracion")
public class Configuracion {

    @Id
    private String clave;

    private String valor;

    private LocalDateTime actualizadoEn;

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

    public LocalDateTime getActualizadoEn() {
        return actualizadoEn;
    }

    public void setActualizadoEn(LocalDateTime actualizadoEn) {
        this.actualizadoEn = actualizadoEn;
    }
}
