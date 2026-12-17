package ar.edu.utn.frba.ddsi.donaciones.repositories;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.juridica.Juridica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.juridica.TipoJuridico;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Humana;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.administrador.Administrador;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeAdministradores;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonantes;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeEntidadesBeneficiarias;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@EntityScan(basePackages = "ar.edu.utn.frba.ddsi.donaciones.models.entities")
@EnableJpaRepositories(basePackages = "ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces")
@ContextConfiguration(classes = RepositorioAdminFiltrosTest.TestConfig.class)
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.url=jdbc:h2:mem:adminfiltros;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class RepositorioAdminFiltrosTest {

    @Configuration
    @EnableAutoConfiguration
    static class TestConfig {
    }

    @Autowired
    private RepositorioDeDonaciones donaciones;

    @Autowired
    private RepositorioDeDonantes donantes;

    @Autowired
    private RepositorioDeEntidadesBeneficiarias entidades;

    @Autowired
    private RepositorioDeAdministradores administradores;

    @Test
    void buscarAdminFiltraYOrdenaPendientesPrimero() {
        Donante ana = donantes.save(new Donante(null, new Humana("Ana", "Perez", 30, 123, null)));
        Donante beto = donantes.save(new Donante(null, new Humana("Beto", "Gomez", 40, 456, null)));

        Donacion enDeposito = new Donacion(ana, null, "Frazadas", List.of(), Estado.EN_DEPOSITO, null, null);
        Donacion pendiente = new Donacion(beto, null, "Arroz", List.of(), Estado.PENDIENTE_INGRESO, null, null);
        donaciones.saveAll(List.of(enDeposito, pendiente));

        var pagina = donaciones.buscarAdmin(null, null, Estado.PENDIENTE_INGRESO, PageRequest.of(0, 10));
        assertThat(pagina.getContent()).extracting(Donacion::getEstado)
                .containsExactly(Estado.PENDIENTE_INGRESO, Estado.EN_DEPOSITO);

        var filtrada = donaciones.buscarAdmin("%arroz%", null, Estado.PENDIENTE_INGRESO, PageRequest.of(0, 10));
        assertThat(filtrada.getContent()).singleElement()
                .satisfies(d -> assertThat(d.getId()).isEqualTo(pendiente.getId()));
    }

    @Test
    void buscarAdminDonantesFiltraPorNombreYTipo() {
        donantes.save(new Donante(null, new Humana("Ana", "Perez", 30, 123, null)));
        var pagina = donantes.buscarAdmin("%ana%", "HUMANA", PageRequest.of(0, 10));
        assertThat(pagina.getContent()).singleElement()
                .satisfies(d -> assertThat(d.getPersona().getNombreDeUsuario()).isEqualTo("Ana Perez"));
    }

    @Test
    void buscarAdminEntidadesFiltraPorTextoYNecesidades() {
        entidades.save(new EntidadBeneficiaria(null,
                new Juridica("Comedor Los Pinos", "Alimentos", TipoJuridico.ONG, "30-12345678-9", List.of())));
        entidades.save(new EntidadBeneficiaria(null,
                new Juridica("Hogar Sur", "Salud", TipoJuridico.INSTITUCION, "30-98765432-1", List.of())));

        var porTexto = entidades.buscarAdmin("%comedor%", null, PageRequest.of(0, 10));
        assertThat(porTexto.getContent()).singleElement()
                .satisfies(e -> assertThat(e.getPersonaJuridica().getRazonSocial()).isEqualTo("Comedor Los Pinos"));

        var sinNecesidades = entidades.buscarAdmin(null, false, PageRequest.of(0, 10));
        assertThat(sinNecesidades.getTotalElements()).isEqualTo(2);
    }

    @Test
    void buscarAdminPorEmailDeContactoUsaLaHumana() {
        Humana humana = new Humana("Maria", "Admin", 30, 33111222, null);
        Mail mail = new Mail("admin@donatrack.org");
        humana.agregarMedioDeContacto(mail);
        humana.getMediosDeContacto().setMedioDeContactoPredeterminado(mail);
        Administrador admin = new Administrador(humana, "María Admin");
        administradores.save(admin);

        assertThat(administradores.buscarPorEmailContacto("ADMIN@donatrack.org"))
                .isPresent()
                .get()
                .extracting(Administrador::getId)
                .isEqualTo(admin.getId());
    }
}
