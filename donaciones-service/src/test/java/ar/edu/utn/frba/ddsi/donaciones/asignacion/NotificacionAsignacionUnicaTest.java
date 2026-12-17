package ar.edu.utn.frba.ddsi.donaciones.asignacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.donaciones.clients.NotificacionesClient;
import ar.edu.utn.frba.ddsi.donaciones.dto.notificaciones.NotificacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.PropuestaAsignacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.CategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.SubcategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.Mail;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.necesidades.Necesidad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.juridica.Juridica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.juridica.TipoJuridico;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Genero;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.humana.Humana;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.EstrategiaNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionDonacionAsignada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaCompletada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaFallida;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionInactividad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionRegistroPersona;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionViaje;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.FabricaEstrategiasNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorAsignaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeNecesidades;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Punto 53: la asignación notifica una sola vez por destinatario")
class NotificacionAsignacionUnicaTest {

  @Test
  @DisplayName("asignarPropuesta + cambiarEstado(ASIGNADO) produce un único aviso por destinatario")
  void notificaUnaSolaVezPorDestinatario() throws Exception {
    NotificacionesClient client = mock(NotificacionesClient.class);
    FabricaEstrategiasNotificacion fabrica = fabricaConEstrategiaReal(client);
    RepositorioDeDonaciones repoDonaciones = mock(RepositorioDeDonaciones.class);
    RepositorioDeNecesidades repoNecesidades = mock(RepositorioDeNecesidades.class);

    Donacion donacion = donacionAsignable();
    when(repoDonaciones.obtenerPorId(donacion.getId())).thenReturn(Optional.of(donacion));

    Necesidad necesidad = mock(Necesidad.class);
    when(necesidad.getId()).thenReturn(UUID.randomUUID());
    PropuestaAsignacion propuesta = mock(PropuestaAsignacion.class);
    when(propuesta.getEntidad()).thenReturn(donacion.getEntidad());
    when(propuesta.getNecesidad()).thenReturn(necesidad);

    SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    GestorAsignaciones gestor = crearGestor(client, repoDonaciones, repoNecesidades, fabrica,
        metricas);

    gestor.asignarPropuesta(donacion, propuesta);
    gestor.cambiarEstado(donacion.getId(), "ASIGNADO", "test");

    // Estrategia: un aviso a la entidad y otro al donante. El camino directo anterior sumaba
    // dos más (los predeterminados) y este verify fallaba con 4.
    verify(client, times(2)).enviarNotificacion(any(NotificacionDTO.class));
    assertEquals(1.0, metricas.counter("tpa.donaciones.transiciones", "estado", "ASIGNADO").count());
  }

  private FabricaEstrategiasNotificacion fabricaConEstrategiaReal(NotificacionesClient client) {
    EnvioDeNotificaciones envio = new EnvioDeNotificaciones(client);
    EnvioDeNotificaciones envioSinEfectos = mock(EnvioDeNotificaciones.class);
    List<EstrategiaNotificacion<?>> estrategias = List.of(
        new NotificacionDonacionAsignada(envio),
        new NotificacionEntregaCompletada(envioSinEfectos),
        new NotificacionEntregaFallida(envioSinEfectos),
        new NotificacionInactividad(envioSinEfectos),
        new NotificacionRegistroPersona(envioSinEfectos),
        new NotificacionViaje(envioSinEfectos));
    return new FabricaEstrategiasNotificacion(estrategias);
  }

  private Donacion donacionAsignable() {
    CategoriaBien categoria = new CategoriaBien("Alimentos");
    SubcategoriaBien subcategoria = new SubcategoriaBien("Leche", categoria);

    Mail mailEntidad = new Mail("entidad@test.com");
    Juridica juridica = new Juridica("Comedor", "Alimentos", TipoJuridico.ONG,
        "30-11111111-9", new ArrayList<>());
    juridica.getMediosDeContacto().agregarMedioDeContacto(mailEntidad);
    juridica.getMediosDeContacto().setMedioDeContactoPredeterminado(mailEntidad);
    EntidadBeneficiaria entidad = new EntidadBeneficiaria(null, juridica);

    Mail mailDonante = new Mail("donante@test.com");
    Humana persona = new Humana("Ana", "Perez", 30, 12345678, Genero.OTRO);
    persona.getMediosDeContacto().agregarMedioDeContacto(mailDonante);
    persona.getMediosDeContacto().setMedioDeContactoPredeterminado(mailDonante);
    Donante donante = new Donante(null, persona);

    Donacion donacion = new Donacion();
    donacion.setId(UUID.randomUUID());
    donacion.setEntidad(entidad);
    donacion.setDonante(donante);
    donacion.setSubcategoria(subcategoria);
    donacion.setDescripcion("Leche");
    donacion.setBienes(new ArrayList<>());
    return donacion;
  }

  /** Antes del fix el gestor tenía un constructor con NotificacionesClient; después ya no. */
  private GestorAsignaciones crearGestor(NotificacionesClient client,
                                         RepositorioDeDonaciones repoDonaciones,
                                         RepositorioDeNecesidades repoNecesidades,
                                         FabricaEstrategiasNotificacion fabrica,
                                         MeterRegistry metricas) {
    try {
      return (GestorAsignaciones) GestorAsignaciones.class
          .getConstructor(NotificacionesClient.class, RepositorioDeDonaciones.class,
              RepositorioDeNecesidades.class, FabricaEstrategiasNotificacion.class)
          .newInstance(client, repoDonaciones, repoNecesidades, fabrica);
    } catch (NoSuchMethodException sinCliente) {
      try {
        return GestorAsignaciones.class
            .getConstructor(RepositorioDeDonaciones.class, RepositorioDeNecesidades.class,
                FabricaEstrategiasNotificacion.class, MeterRegistry.class)
            .newInstance(repoDonaciones, repoNecesidades, fabrica, metricas);
      } catch (ReflectiveOperationException e) {
        throw new IllegalStateException("No se pudo construir GestorAsignaciones", e);
      }
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("No se pudo construir GestorAsignaciones", e);
    }
  }
}
