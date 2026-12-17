package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.EnvioDeNotificaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.FabricaEstrategiasNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.EstrategiaNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionDonacionAsignada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaCompletada;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionEntregaFallida;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionInactividad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionRegistroPersona;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.estrategias.NotificacionViaje;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeNecesidades;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GestorAsignacionesEstadoLogisticoTest {

    @Test
    void noPermiteForzarEstadosDeEntregaDesdeElCambioManual() {
        for (Estado estado : new Estado[] {
                Estado.EN_TRASLADO, Estado.ENTREGADO, Estado.ENTREGA_FALLIDA
        }) {
            Donacion donacion = donacionEn(Estado.LISTA_PARA_ENTREGAR);
            RepositorioDeDonaciones repositorio = repositorioCon(donacion);
            GestorAsignaciones gestor = gestor(repositorio);

            assertThrows(IllegalArgumentException.class,
                    () -> gestor.cambiarEstado(donacion.getId(), estado.name(), "cambio manual"));

            assertEquals(Estado.LISTA_PARA_ENTREGAR, donacion.getEstado());
            verify(repositorio, never()).guardar(donacion);
        }
    }

    @Test
    void noPermiteModificarManualmenteUnaDonacionEnElFlujoLogistico() {
        for (Estado estado : new Estado[] {
                Estado.EN_TRASLADO, Estado.ENTREGADO, Estado.ENTREGA_FALLIDA
        }) {
            Donacion donacion = donacionEn(estado);
            RepositorioDeDonaciones repositorio = repositorioCon(donacion);
            GestorAsignaciones gestor = gestor(repositorio);

            assertThrows(IllegalArgumentException.class,
                    () -> gestor.cambiarEstado(
                            donacion.getId(), Estado.LISTA_PARA_ENTREGAR.name(), "cambio manual"));

            assertEquals(estado, donacion.getEstado());
            verify(repositorio, never()).guardar(donacion);
        }
    }

    private Donacion donacionEn(Estado estado) {
        Donacion donacion = new Donacion();
        donacion.setId(UUID.randomUUID());
        donacion.setEstado(estado);
        return donacion;
    }

    private RepositorioDeDonaciones repositorioCon(Donacion donacion) {
        RepositorioDeDonaciones repositorio = mock(RepositorioDeDonaciones.class);
        when(repositorio.obtenerPorId(donacion.getId())).thenReturn(Optional.of(donacion));
        return repositorio;
    }

    private GestorAsignaciones gestor(RepositorioDeDonaciones repositorio) {
        return new GestorAsignaciones(
                repositorio,
                mock(RepositorioDeNecesidades.class),
                fabricaSinEfectos(),
                new SimpleMeterRegistry());
    }

    private FabricaEstrategiasNotificacion fabricaSinEfectos() {
        EnvioDeNotificaciones envio = mock(EnvioDeNotificaciones.class);
        List<EstrategiaNotificacion<?>> estrategias = List.of(
                new NotificacionDonacionAsignada(envio),
                new NotificacionEntregaCompletada(envio),
                new NotificacionEntregaFallida(envio),
                new NotificacionInactividad(envio),
                new NotificacionRegistroPersona(envio),
                new NotificacionViaje(envio));
        return new FabricaEstrategiasNotificacion(estrategias);
    }
}
