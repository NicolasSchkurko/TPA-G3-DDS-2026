package ar.edu.utn.frba.ddsi.donaciones.personas;

import ar.edu.utn.frba.ddsi.donaciones.dto.admin.AdminDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.MediosContactoDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.administrador.Administrador;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("AdminDTO <-> Administrador")
class AdminDTOTest {

    private static AdminDTO dtoBase() {
        AdminDTO dto = new AdminDTO();
        dto.setId(UUID.randomUUID().toString());
        dto.setNombreAMostrar("Admin Prueba");
        dto.setNombre("Ana");
        dto.setApellido("Admin");
        dto.setEdad(30);
        dto.setNumeroDeDocumento(30123456);
        dto.setGenero("MUJER");
        return dto;
    }

    @Test
    @DisplayName("El contacto principal y el email quedan en la Humana, sin duplicar si coinciden")
    void toDomainConEmailYContactoDistinto() {
        AdminDTO dto = dtoBase();
        dto.setEmail("ana@cuenta.com");
        dto.setMedioDeContacto(new MediosContactoDTO("WHATSAPP", "1122334455"));

        Administrador admin = dto.toDomain();

        var medios = admin.getHumano().getMediosDeContacto();
        assertEquals(2, medios.getListaMediosDeContacto().size());
        assertTrue(medios.getListaMediosDeContacto().stream().anyMatch(Mail.class::isInstance));
        assertEquals("WHATSAPP", medios.getMedioDeContactoPredeterminado().getTipo());
        assertEquals("1122334455", medios.getMedioDeContactoPredeterminado().getValor());
        assertSame(medios.getMedioDeContactoPredeterminado(), admin.getContacto());
    }

    @Test
    @DisplayName("Si el contacto elegido es el mismo email de la cuenta, no se duplica")
    void toDomainNoDuplicaEmailComoContacto() {
        AdminDTO dto = dtoBase();
        dto.setEmail("ana@cuenta.com");
        dto.setMedioDeContacto(new MediosContactoDTO("EMAIL", "ana@cuenta.com"));

        Administrador admin = dto.toDomain();

        var medios = admin.getHumano().getMediosDeContacto();
        assertEquals(1, medios.getListaMediosDeContacto().size());
        assertSame(medios.getListaMediosDeContacto().get(0), medios.getMedioDeContactoPredeterminado());
        assertInstanceOf(Mail.class, admin.getContacto());
        assertSame(medios.getListaMediosDeContacto().get(0), admin.getContacto());
    }

    @Test
    @DisplayName("Sin email de cuenta, el contacto elegido es el único medio y el predeterminado")
    void toDomainSinEmail() {
        AdminDTO dto = dtoBase();
        dto.setMedioDeContacto(new MediosContactoDTO("TELEFONO", "1144445555"));

        Administrador admin = dto.toDomain();

        var medios = admin.getHumano().getMediosDeContacto();
        assertEquals(1, medios.getListaMediosDeContacto().size());
        assertEquals("TELEFONO", admin.getContacto().getTipo());
        assertEquals("1144445555", admin.getContacto().getValor());
    }

    @Test
    @DisplayName("Sin medio de contacto se rechaza el alta")
    void toDomainSinContactoFalla() {
        AdminDTO dto = dtoBase();

        assertThrows(IllegalArgumentException.class, dto::toDomain);
    }

    @Test
    @DisplayName("from recupera email de cuenta y contacto principal desde la Humana")
    void fromRecuperaEmailYContacto() {
        AdminDTO original = dtoBase();
        original.setEmail("ana@cuenta.com");
        original.setMedioDeContacto(new MediosContactoDTO("WHATSAPP", "1122334455"));
        Administrador admin = original.toDomain();

        AdminDTO dto = AdminDTO.from(admin);

        assertEquals("ana@cuenta.com", dto.getEmail());
        assertEquals("WHATSAPP", dto.getMedioDeContacto().getTipo());
        assertEquals("1122334455", dto.getMedioDeContacto().getValor());
    }

    @Test
    @DisplayName("from usa el contacto Mail como email si no hay otro mail en la colección")
    void fromConMailComoContacto() {
        AdminDTO original = dtoBase();
        original.setMedioDeContacto(new MediosContactoDTO("EMAIL", "unico@cuenta.com"));
        Administrador admin = original.toDomain();

        AdminDTO dto = AdminDTO.from(admin);

        assertEquals("unico@cuenta.com", dto.getEmail());
        assertEquals("EMAIL", dto.getMedioDeContacto().getTipo());
        assertFalse(admin.getHumano().getMediosDeContacto().getListaMediosDeContacto().isEmpty());
    }
}
