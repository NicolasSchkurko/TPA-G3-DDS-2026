package ar.edu.utn.frba.ddsi.donaciones.models.entities.administrador;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Humana;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
public class Administrador {
    @Id
    private UUID id = UUID.randomUUID();

    // Identificador inmutable de la cuenta de Keycloak vinculada a este administrador.
    @Column(name = "keycloak_sub", unique = true, length = 36)
    private String keycloakSub;

    // ManyToOne (no OneToOne): la Humana vive en su propio repositorio (RepositorioDePersonas), igual que
    // Juridica para EntidadBeneficiaria. Sin cascade REMOVE: dar de baja el administrador no debe borrar la
    // Persona asociada.
    @ManyToOne(cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinColumn(name = "humano_id")
    private Humana humano;

    private String nombreAMostrar;

    protected Administrador() {
        // Constructor requerido por JPA/Hibernate.
    }

    public Administrador(Humana humano, String nombreAMostrar) {
        this.humano = humano;
        this.nombreAMostrar = nombreAMostrar;
    }

    /** Contacto principal del administrador: delega en los medios de contacto de su Humana. */
    public MedioDeContacto getContacto() {
        if (humano == null || humano.getMediosDeContacto() == null) {
            return null;
        }
        MediosDeContacto medios = humano.getMediosDeContacto();
        if (medios.getMedioDeContactoPredeterminado() != null) {
            return medios.getMedioDeContactoPredeterminado();
        }
        return medios.getListaMediosDeContacto() == null || medios.getListaMediosDeContacto().isEmpty()
                ? null
                : medios.getListaMediosDeContacto().get(0);
    }
}
