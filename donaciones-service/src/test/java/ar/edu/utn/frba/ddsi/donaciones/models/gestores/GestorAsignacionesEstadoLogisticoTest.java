package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.Donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.Donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.ServicioMensaje.EstrategiaNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.ServicioMensaje.FabricaEstrategiasNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.ServicioNotificaciones.TipoEventoNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeNecesidades;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.ArrayList;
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
        List<EstrategiaNotificacion> estrategias = new ArrayList<>();
        for (TipoEventoNotificacion tipo : TipoEventoNotificacion.values()) {
            estrategias.add(new EstrategiaNotificacion() {
                    @Override
                    public TipoEventoNotificacion getTipoEvento() {
                        return tipo;
                    }

                    @Override
                    public void ejecutar(Object datos) {
                    }
                });
        }
        return new FabricaEstrategiasNotificacion(estrategias);
    }
}
