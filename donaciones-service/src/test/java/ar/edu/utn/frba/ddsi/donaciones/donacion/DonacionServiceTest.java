package ar.edu.utn.frba.ddsi.donaciones.donacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.donaciones.dto.personadonante.FormularioRequestDTO;
import ar.edu.utn.frba.ddsi.donaciones.messaging.ProductorLogistica;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.ResultadoMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorAsignaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorFormulario;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeBienes;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonantes;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeEntidadesBeneficiarias;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeFormularios;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeResultadosMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorCatalogo;
import ar.edu.utn.frba.ddsi.donaciones.services.DonacionService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;

@DisplayName("DonacionService")
class DonacionServiceTest {

  @Nested
  @DisplayName("Barrido de matchmaking")
  class BarridoMatchmaking {

    @Test
    @DisplayName("usa ids y un único conteo agregado por corrida, no findAll")
    void barridoNoCargaTablasEnteras() {
      RepositorioDeDonaciones repoDonaciones = mock(RepositorioDeDonaciones.class);
      RepositorioDeEntidadesBeneficiarias repoEntidades = mock(RepositorioDeEntidadesBeneficiarias.class);

      UUID primera = UUID.randomUUID();
      UUID segunda = UUID.randomUUID();
      Donacion donacion1 = new Donacion();
      donacion1.setId(primera);
      Donacion donacion2 = new Donacion();
      donacion2.setId(segunda);
      when(repoDonaciones.buscarIdsSinAsignar()).thenReturn(List.of(primera, segunda));
      when(repoDonaciones.obtenerPorId(primera)).thenReturn(Optional.of(donacion1));
      when(repoDonaciones.obtenerPorId(segunda)).thenReturn(Optional.of(donacion2));
      when(repoDonaciones.contarEntregadasUltimoTrimestrePorEntidad(any())).thenReturn(Map.of());
      when(repoEntidades.obtenerTodasActivas()).thenReturn(List.of());

      DonacionService service = service(
          repoDonaciones, repoEntidades, mock(RepositorioDeResultadosMatchmaking.class));

      service.ejecutarMatchmakingADemanda();

      verify(repoDonaciones, times(1)).buscarIdsSinAsignar();
      verify(repoDonaciones, times(1)).contarEntregadasUltimoTrimestrePorEntidad(any());
      verify(repoDonaciones, never()).buscarDonacionesSinAsignar();
      verify(repoEntidades, times(2)).obtenerTodasActivas();
      verify(repoEntidades, never()).obtenerTodas();
    }
  }

  @Nested
  @DisplayName("Eliminar donación")
  class EliminarDonacion {

    @Test
    @DisplayName("borra primero el resultado de matchmaking y después la donación")
    void eliminarDonacionBorraElResultadoPrimero() {
      RepositorioDeDonaciones repoDonaciones = mock(RepositorioDeDonaciones.class);
      RepositorioDeResultadosMatchmaking repoResultados =
          mock(RepositorioDeResultadosMatchmaking.class);
      UUID id = UUID.randomUUID();

      DonacionService service = service(
          repoDonaciones, mock(RepositorioDeEntidadesBeneficiarias.class), repoResultados);

      service.eliminarDonacion(id);

      InOrder orden = inOrder(repoResultados, repoDonaciones);
      // El servicio limpia todos los resultados (incluidos duplicados históricos) antes del DELETE.
      orden.verify(repoResultados).eliminarResultadosPorDonacionId(id);
      orden.verify(repoDonaciones).eliminarPorId(id);
    }
  }

  @Nested
  @DisplayName("Contador de negocio tpa.donaciones.creadas")
  class ContadorDonacionesCreadas {

    @Test
    @DisplayName("suma la cantidad de donaciones del formulario, no una sola por request")
    void cuentaPorDonacionYNoPorFormulario() {
      // Un formulario genera una donación por subcategoría, así que contar formularios
      // subestimaría el volumen real. El panel mide donaciones.
      SimpleMeterRegistry metricas = new SimpleMeterRegistry();
      GestorFormulario gestorFormulario = mock(GestorFormulario.class);
      when(gestorFormulario.procesarFormulario(any(), any()))
          .thenReturn(List.of(mock(Donacion.class), mock(Donacion.class), mock(Donacion.class)));

      DonacionService service = serviceConFormulario(gestorFormulario, metricas);

      service.procesarFormulario(new FormularioRequestDTO());

      assertEquals(3.0, metricas.counter("tpa.donaciones.creadas").count());
    }

    @Test
    @DisplayName("un formulario que no genera donaciones no mueve el contador")
    void formularioVacioNoCuenta() {
      SimpleMeterRegistry metricas = new SimpleMeterRegistry();
      GestorFormulario gestorFormulario = mock(GestorFormulario.class);
      when(gestorFormulario.procesarFormulario(any(), any())).thenReturn(List.of());

      DonacionService service = serviceConFormulario(gestorFormulario, metricas);

      service.procesarFormulario(new FormularioRequestDTO());

      assertEquals(0.0, metricas.counter("tpa.donaciones.creadas").count());
    }

    @Test
    @DisplayName("si el donante no existe no se cuenta nada: la donación nunca se creó")
    void donanteInexistenteNoCuenta() {
      SimpleMeterRegistry metricas = new SimpleMeterRegistry();
      GestorFormulario gestorFormulario = mock(GestorFormulario.class);
      RepositorioDeDonantes repoDonantes = mock(RepositorioDeDonantes.class);
      when(repoDonantes.buscarPorId(any())).thenReturn(Optional.empty());

      DonacionService service = service(
          mock(RepositorioDeDonaciones.class),
          mock(RepositorioDeEntidadesBeneficiarias.class),
          mock(RepositorioDeResultadosMatchmaking.class),
          repoDonantes, gestorFormulario, metricas);

      assertThrows(IllegalArgumentException.class,
          () -> service.procesarFormulario(new FormularioRequestDTO()));

      assertEquals(0.0, metricas.counter("tpa.donaciones.creadas").count());
    }

    @Test
    @DisplayName("solo origen ADMIN crea la donación en EN_DEPOSITO")
    void origenAdminCreaEnDeposito() {
      GestorFormulario gestorFormulario = mock(GestorFormulario.class);
      when(gestorFormulario.procesarFormulario(any(), any())).thenReturn(List.of());
      DonacionService service = serviceConFormulario(gestorFormulario, new SimpleMeterRegistry());
      FormularioRequestDTO request = new FormularioRequestDTO();
      request.setOrigen("ADMIN");

      service.procesarFormulario(request);

      verify(gestorFormulario).procesarFormulario(any(), eq(Estado.EN_DEPOSITO));
    }

    @Test
    @DisplayName("sin origen, DONANTE o un origen desconocido crea la donación en PENDIENTE_INGRESO")
    void origenAusenteOEnDesconocidoCreaPendienteIngreso() {
      for (String origen : new String[] {null, "", "DONANTE", "OTRO"}) {
        GestorFormulario gestorFormulario = mock(GestorFormulario.class);
        when(gestorFormulario.procesarFormulario(any(), any())).thenReturn(List.of());
        DonacionService service = serviceConFormulario(gestorFormulario, new SimpleMeterRegistry());
        FormularioRequestDTO request = new FormularioRequestDTO();
        request.setOrigen(origen);

        service.procesarFormulario(request);

        verify(gestorFormulario).procesarFormulario(any(), eq(Estado.PENDIENTE_INGRESO));
      }
    }

    private DonacionService serviceConFormulario(GestorFormulario gestorFormulario,
                                                 SimpleMeterRegistry metricas) {
      RepositorioDeDonantes repoDonantes = mock(RepositorioDeDonantes.class);
      when(repoDonantes.buscarPorId(any())).thenReturn(Optional.of(mock(Donante.class)));
      return service(
          mock(RepositorioDeDonaciones.class),
          mock(RepositorioDeEntidadesBeneficiarias.class),
          mock(RepositorioDeResultadosMatchmaking.class),
          repoDonantes, gestorFormulario, metricas);
    }
  }

  private static DonacionService service(RepositorioDeDonaciones repoDonaciones,
                                         RepositorioDeEntidadesBeneficiarias repoEntidades,
                                         RepositorioDeResultadosMatchmaking repoResultados,
                                         RepositorioDeDonantes repoDonantes,
                                         GestorFormulario gestorFormulario,
                                         SimpleMeterRegistry metricas) {
    return new DonacionService(
        mock(GestorAsignaciones.class),
        gestorFormulario,
        mock(GestorMatchmaking.class),
        mock(GestorCatalogo.class),
        repoDonaciones,
        repoDonantes,
        mock(RepositorioDeFormularios.class),
        repoEntidades,
        repoResultados,
        mock(RepositorioDeBienes.class),
        mock(ProductorLogistica.class),
        mock(PlatformTransactionManager.class),
        metricas);
  }

  private static DonacionService service(RepositorioDeDonaciones repoDonaciones,
                                         RepositorioDeEntidadesBeneficiarias repoEntidades,
                                         RepositorioDeResultadosMatchmaking repoResultados) {
    return service(repoDonaciones, repoEntidades, repoResultados,
        mock(RepositorioDeDonantes.class), mock(GestorFormulario.class),
        new SimpleMeterRegistry());
  }
}
