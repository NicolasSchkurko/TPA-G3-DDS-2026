package ar.edu.utn.frba.ddsi.donaciones.dto.admin;

import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.MediosContactoDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Genero;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Humana;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.administrador.Administrador;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AdminDTO {
    private String id;
    private String nombreAMostrar;
    private String nombre;
    private String apellido;
    private int edad;
    private int numeroDeDocumento;
    private String genero;
    private MediosContactoDTO medioDeContacto;
    private String email;

    /** Identificador inmutable de la cuenta de Keycloak. Solo se acepta al crear, nunca se expone. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String keycloakSub;

    public Administrador toDomain() {
        Genero gen = (this.genero != null) ? Genero.valueOf(this.genero.toUpperCase()) : Genero.OTRO;
        MedioDeContacto contacto = (this.medioDeContacto != null) ? this.medioDeContacto.toDomain() : null;
        if (contacto == null) {
            throw new IllegalArgumentException("El administrador debe tener un medio de contacto asignado.");
        }
        if (this.email != null && !this.email.isBlank() && !this.email.contains("@")) {
            throw new IllegalArgumentException("Ingresá un correo electrónico válido");
        }
        Humana humano = new Humana(this.nombre, this.apellido, this.edad, this.numeroDeDocumento, gen);
        MediosDeContacto medios = humano.getMediosDeContacto();
        if (this.email != null && !this.email.isBlank()) {
            medios.agregarMedioDeContacto(new Mail(this.email));
        }
        // El contacto elegido es el principal; si coincide con el mail de la cuenta no se duplica.
        MedioDeContacto contactoPrincipal = medios.getListaMediosDeContacto().stream()
                .filter(m -> m.equals(contacto))
                .findFirst()
                .orElseGet(() -> {
                    medios.agregarMedioDeContacto(contacto);
                    return contacto;
                });
        medios.setMedioDeContactoPredeterminado(contactoPrincipal);
        Administrador admin = new Administrador(humano, this.nombreAMostrar);
        if (this.id != null && !this.id.isBlank()) {
            admin.setId(UUID.fromString(this.id.trim()));
        }
        return admin;
    }

    public static AdminDTO from(Administrador admin) {
        if (admin == null) {
            return null;
        }
        AdminDTO dto = new AdminDTO();
        dto.setId(String.valueOf(admin.getId()));
        dto.setNombreAMostrar(admin.getNombreAMostrar());

        if (admin.getHumano() != null) {
            dto.setNombre(admin.getHumano().getNombre());
            dto.setApellido(admin.getHumano().getApellido());
            dto.setEdad(admin.getHumano().getEdad());
            dto.setNumeroDeDocumento(admin.getHumano().getNumeroDeDocumento());
            dto.setGenero(admin.getHumano().getGenero() != null ? admin.getHumano().getGenero().name() : null);
            if (admin.getHumano().getMediosDeContacto() != null
                    && admin.getHumano().getMediosDeContacto().getListaMediosDeContacto() != null) {
                for (MedioDeContacto medio : admin.getHumano().getMediosDeContacto().getListaMediosDeContacto()) {
                    if (medio instanceof Mail mail) {
                        dto.setEmail(mail.getDireccionMail());
                        break;
                    }
                }
            }
        }
        MedioDeContacto contacto = admin.getContacto();
        if (contacto != null) {
            dto.setMedioDeContacto(MediosContactoDTO.from(contacto));
            if (dto.getEmail() == null && contacto instanceof Mail mail) {
                dto.setEmail(mail.getDireccionMail());
            }
        }
        return dto;
    }
}
