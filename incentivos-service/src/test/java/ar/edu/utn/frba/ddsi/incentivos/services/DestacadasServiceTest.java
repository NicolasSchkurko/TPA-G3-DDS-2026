package ar.edu.utn.frba.ddsi.incentivos.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.incentivos.exceptions.DatosInvalidosException;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.actividad.ImpactoDonacion;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioDonaciones;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.DestacadasPorMagnitud;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.DestacadasPorMision;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.EstrategiaDestacadas;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.destacadas.FabricaEstrategiasDestacadas;
import ar.edu.utn.frba.ddsi.incentivos.services.configuracion.ConfiguracionService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

@DisplayName("DestacadasService: límite, estrategia y datos públicos")
class DestacadasServiceTest {

    private static final int LIMITE_PREDETERMINADO = 30;

    private RepositorioDonaciones repositorio;
    private Specification<ImpactoDonacion> filtroMision;
    private Specification<ImpactoDonacion> filtroMagnitud;
    private Sort ordenMision;
    private Sort ordenMagnitud;
    private DestacadasService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repositorio = mock(RepositorioDonaciones.class);
        filtroMision = mock(Specification.class);
        filtroMagnitud = mock(Specification.class);
        ordenMision = Sort.by(Sort.Order.desc("fechaEntrega"));
        ordenMagnitud = Sort.by(Sort.Order.desc("cantidadBienes"));

        EstrategiaDestacadas porMision = mock(EstrategiaDestacadas.class);
        when(porMision.nombre()).thenReturn(DestacadasPorMision.NOMBRE);
        when(porMision.filtro()).thenReturn(filtroMision);
        when(porMision.orden()).thenReturn(ordenMision);

        EstrategiaDestacadas porMagnitud = mock(EstrategiaDestacadas.class);
        when(porMagnitud.nombre()).thenReturn(DestacadasPorMagnitud.NOMBRE);
        when(porMagnitud.filtro()).thenReturn(filtroMagnitud);
        when(porMagnitud.orden()).thenReturn(ordenMagnitud);

        ConfiguracionService configuracion = mock(ConfiguracionService.class);
        when(configuracion.obtener(any(), any()))
                .thenAnswer(invocacion -> invocacion.getArgument(1));
        when(configuracion.entero(any(), anyInt()))
                .thenAnswer(invocacion -> invocacion.getArgument(1));

        service = new DestacadasService(
                repositorio,
                new FabricaEstrategiasDestacadas(List.of(porMision, porMagnitud)),
                configuracion,
                DestacadasPorMision.NOMBRE,
                LIMITE_PREDETERMINADO);
    }

    @Test
    @DisplayName("sin estrategia ni límite usa el filtro, el orden y el límite configurados")
    void usaEstrategiaYLimitePredeterminados() {
        when(repositorio.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.obtenerDestacadas(null, null);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repositorio).findAll(eq(filtroMision), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(LIMITE_PREDETERMINADO);
        assertThat(captor.getValue().getSort()).isEqualTo(ordenMision);
        verify(repositorio, never()).findAll(eq(filtroMagnitud), any(Pageable.class));
    }

    @Test
    @DisplayName("la estrategia explícita reemplaza a la configurada")
    void usaLaEstrategiaPedida() {
        when(repositorio.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.obtenerDestacadas(5, " Magnitud ");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repositorio).findAll(eq(filtroMagnitud), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
        assertThat(captor.getValue().getSort()).isEqualTo(ordenMagnitud);
        verify(repositorio, never()).findAll(eq(filtroMision), any(Pageable.class));
    }

    @Test
    @DisplayName("mapea solo los datos públicos de la donación")
    void mapeaSoloDatosPublicos() {
        UUID idDonacion = UUID.randomUUID();
        LocalDateTime fecha = LocalDateTime.of(2026, 5, 1, 10, 0);
        ImpactoDonacion donacion = new ImpactoDonacion(
                idDonacion, UUID.randomUUID(), "Comedor Los Piletones", 12,
                fecha, "ALIMENTOS", "MERCEARIA", "ENTREGADA");
        when(repositorio.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(donacion)));

        var resultado = service.obtenerDestacadas(5, "mision").get(0);

        assertThat(resultado.idDonacion()).isEqualTo(idDonacion);
        assertThat(resultado.fechaEntrega()).isEqualTo(fecha);
        assertThat(resultado.cantidadBienes()).isEqualTo(12);
        assertThat(resultado.categoria()).isEqualTo("ALIMENTOS");
        assertThat(resultado.subCategoria()).isEqualTo("MERCEARIA");
        assertThat(resultado.entidadBeneficiaria()).isEqualTo("Comedor Los Piletones");
    }

    @Test
    @DisplayName("rechaza límites fuera de 1..100")
    void rechazaLimitesFueraDeRango() {
        assertThatThrownBy(() -> service.obtenerDestacadas(0, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.obtenerDestacadas(101, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("una estrategia inexistente responde 400 con las opciones válidas")
    void rechazaEstrategiaInexistente() {
        assertThatThrownBy(() -> service.obtenerDestacadas(null, "inexistente"))
                .isInstanceOf(DatosInvalidosException.class)
                .hasMessageContaining("magnitud")
                .hasMessageContaining("mision");
    }
}
