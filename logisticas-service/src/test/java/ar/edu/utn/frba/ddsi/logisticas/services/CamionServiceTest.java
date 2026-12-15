package ar.edu.utn.frba.ddsi.logisticas.services;

import ar.edu.utn.frba.ddsi.logisticas.dto.camion.CamionDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import ar.edu.utn.frba.ddsi.logisticas.models.gestores.GestorCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioCamiones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioChoferes;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.EstadoRuta;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("CamionService")
class CamionServiceTest {

    @Mock private RepositorioCamiones repoCamiones;
    @Mock private RepositorioChoferes repoChoferes;
    @Mock private RepositorioRutas repoRutas;

    private CamionService service;

    @BeforeEach
    void setUp() {
        service = new CamionService(new GestorCamiones(), repoCamiones, repoChoferes, repoRutas);
    }

    // update: chofer

    @Test
    @DisplayName("Sin idChofer en el body, el chofer asignado se conserva")
    void sinIdChoferConservaElChofer() {
        Chofer chofer = new Chofer(UUID.randomUUID(), "Ana");
        Camion camion = new Camion(chofer, "AAA111", 10.0, 3.0, 1000.0, true);
        when(repoCamiones.findById("AAA111")).thenReturn(Optional.of(camion));

        CamionDTO dto = new CamionDTO();
        dto.setDisponible(false);
        dto.setCapacidadCarga(2000.0);

        CamionDTO resultado = service.update("AAA111", dto);

        assertThat(camion.getChofer()).isNotNull();
        assertThat(camion.getChofer().getIdChofer()).isEqualTo(chofer.getIdChofer());
        assertThat(resultado.getIdChofer()).isEqualTo(chofer.getIdChofer());
        assertThat(resultado.getDisponible()).isFalse();
        assertThat(resultado.getCapacidadCarga()).isEqualTo(2000.0);
    }

    @Test
    @DisplayName("Con idChofer válido, el chofer sí se actualiza")
    void conIdChoferActualizaElChofer() {
        Chofer viejo = new Chofer(UUID.randomUUID(), "Viejo");
        Chofer nuevo = new Chofer(UUID.randomUUID(), "Nuevo");
        Camion camion = new Camion(viejo, "BBB222", 10.0, 3.0, 1000.0, true);
        when(repoCamiones.findById("BBB222")).thenReturn(Optional.of(camion));
        when(repoChoferes.findById(nuevo.getIdChofer())).thenReturn(Optional.of(nuevo));

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(nuevo.getIdChofer());

        CamionDTO resultado = service.update("BBB222", dto);

        assertThat(camion.getChofer().getIdChofer()).isEqualTo(nuevo.getIdChofer());
        assertThat(resultado.getIdChofer()).isEqualTo(nuevo.getIdChofer());
    }

    @Test
    @DisplayName("Con una ruta activa no se puede cambiar el chofer del camión")
    void conRutaActivaNoCambiaElChofer() {
        Chofer viejo = new Chofer(UUID.randomUUID(), "Viejo");
        Chofer nuevo = new Chofer(UUID.randomUUID(), "Nuevo");
        Camion camion = new Camion(viejo, "DDD444", 10.0, 3.0, 1000.0, true);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.EN_CURSO);
        when(repoCamiones.findById("DDD444")).thenReturn(Optional.of(camion));
        when(repoChoferes.findById(nuevo.getIdChofer())).thenReturn(Optional.of(nuevo));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(org.mockito.ArgumentMatchers.eq("DDD444"), any()))
                .thenReturn(Optional.of(ruta));

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(nuevo.getIdChofer());

        assertThatThrownBy(() -> service.update("DDD444", dto))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ruta en curso");
        assertThat(camion.getChofer().getIdChofer()).isEqualTo(viejo.getIdChofer());
        verify(repoCamiones, never()).save(any());
    }

    @Test
    @DisplayName("Con una ruta activa se pueden cambiar otros datos si el chofer es el mismo")
    void conRutaActivaMismoChoferPermiteEditar() {
        Chofer chofer = new Chofer(UUID.randomUUID(), "Mismo");
        Camion camion = new Camion(chofer, "EEE555", 10.0, 3.0, 1000.0, true);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.PROGRAMADA);
        when(repoCamiones.findById("EEE555")).thenReturn(Optional.of(camion));
        when(repoChoferes.findById(chofer.getIdChofer())).thenReturn(Optional.of(chofer));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(org.mockito.ArgumentMatchers.eq("EEE555"), any()))
                .thenReturn(Optional.of(ruta));

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(chofer.getIdChofer());
        dto.setAltura(4.0);

        assertThatCode(() -> service.update("EEE555", dto)).doesNotThrowAnyException();
        assertThat(camion.getDisponible()).isFalse();
    }

    @Test
    @DisplayName("Con ruta activa no se puede marcar el camión como disponible por PATCH")
    void conRutaActivaNoSePuedeCambiarADisponible() {
        Camion camion = new Camion("GGG777", 10.0, 3.0, 1000.0, false);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.PROGRAMADA);
        when(repoCamiones.findById("GGG777")).thenReturn(Optional.of(camion));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(org.mockito.ArgumentMatchers.eq("GGG777"), any()))
                .thenReturn(Optional.of(ruta));

        assertThatThrownBy(() -> service.cambiarDisponibilidad("GGG777", java.util.Map.of("disponible", true)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ruta programada");
        assertThat(camion.getDisponible()).isFalse();
        verify(repoCamiones, never()).save(any());
    }

    @Test
    @DisplayName("Con ruta activa la edición no puede dejar el camión disponible")
    void conRutaActivaUpdateNoPoneDisponible() {
        Camion camion = new Camion("HHH888", 10.0, 3.0, 1000.0, false);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.EN_CURSO);
        when(repoCamiones.findById("HHH888")).thenReturn(Optional.of(camion));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(org.mockito.ArgumentMatchers.eq("HHH888"), any()))
                .thenReturn(Optional.of(ruta));

        CamionDTO dto = new CamionDTO();
        dto.setDisponible(true);
        assertThatThrownBy(() -> service.update("HHH888", dto))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ruta en curso");
        verify(repoCamiones, never()).save(any());
    }

    @Test
    @DisplayName("Con ruta activa no se puede eliminar el camión")
    void conRutaActivaNoSePuedeEliminar() {
        Camion camion = new Camion("III999", 10.0, 3.0, 1000.0, false);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.PROGRAMADA);
        when(repoCamiones.findById("III999")).thenReturn(Optional.of(camion));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(org.mockito.ArgumentMatchers.eq("III999"), any()))
                .thenReturn(Optional.of(ruta));

        assertThatThrownBy(() -> service.delete("III999"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Finalizá la ruta primero");
        verify(repoCamiones, never()).deleteById("III999");
    }

    @Test
    @DisplayName("No se puede asignar un chofer que ya maneja otra ruta activa")
    void choferOcupadoEnOtraRutaFalla() {
        Chofer nuevo = new Chofer(UUID.randomUUID(), "Ocupado");
        Camion camion = new Camion("FFF666", 10.0, 3.0, 1000.0, true);
        Ruta ruta = org.mockito.Mockito.mock(Ruta.class);
        when(ruta.getEstado()).thenReturn(EstadoRuta.PROGRAMADA);
        when(repoCamiones.findById("FFF666")).thenReturn(Optional.of(camion));
        when(repoChoferes.findById(nuevo.getIdChofer())).thenReturn(Optional.of(nuevo));
        when(repoRutas.findFirstByCamionAsignadoPatenteAndEstadoIn(any(), any())).thenReturn(Optional.empty());
        when(repoRutas.findFirstByCamionAsignadoChoferIdChoferAndEstadoIn(org.mockito.ArgumentMatchers.eq(nuevo.getIdChofer()), any()))
                .thenReturn(Optional.of(ruta));

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(nuevo.getIdChofer());

        assertThatThrownBy(() -> service.update("FFF666", dto))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ya tiene una ruta programada");
    }

    @Test
    @DisplayName("Con idChofer inexistente responde recurso no encontrado y no toca el camión")
    void conIdChoferInexistenteFalla() {
        Chofer viejo = new Chofer(UUID.randomUUID(), "Viejo");
        Camion camion = new Camion(viejo, "CCC333", 10.0, 3.0, 1000.0, true);

        UUID inexistente = UUID.randomUUID();
        when(repoChoferes.findById(inexistente)).thenReturn(Optional.empty());

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(inexistente);

        assertThatThrownBy(() -> service.update("CCC333", dto))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThat(camion.getChofer().getIdChofer()).isEqualTo(viejo.getIdChofer());
        verify(repoCamiones, never()).save(any());
    }

    @Test
    @DisplayName("Con idChofer inactivo responde recurso no encontrado")
    void conIdChoferInactivoFalla() {
        Chofer inactivo = new Chofer(UUID.randomUUID(), "Baja");
        inactivo.darDeBaja();
        when(repoChoferes.findById(inactivo.getIdChofer())).thenReturn(Optional.of(inactivo));

        CamionDTO dto = new CamionDTO();
        dto.setIdChofer(inactivo.getIdChofer());

        assertThatThrownBy(() -> service.update("DDD444", dto))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(repoCamiones, never()).save(any());
    }

    @Test
    @DisplayName("Con patente inexistente responde recurso no encontrado y no guarda")
    void conPatenteInexistenteFalla() {
        when(repoCamiones.findById("ZZZ999")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("ZZZ999", new CamionDTO()))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("Camión no encontrado");
        verify(repoCamiones, never()).save(any());
    }

    // delete

    @Test
    @DisplayName("Borrar un camión que existe no tira excepción")
    void borrarCamionExistenteNoTira() {
        when(repoCamiones.findById("AB123CD"))
                .thenReturn(Optional.of(new Camion("AB123CD", 10.0, 3.0, 1000.0, true)));

        assertThatCode(() -> service.delete("AB123CD")).doesNotThrowAnyException();

        verify(repoCamiones).deleteById("AB123CD");
    }

    @Test
    @DisplayName("Borrar un camión que no existe tira y NO intenta borrar")
    void borrarCamionInexistenteTira() {
        when(repoCamiones.findById("AB123CD")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete("AB123CD"))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("Camión no encontrado");

        verify(repoCamiones, never()).deleteById("AB123CD");
    }

    // paginación

    @Test
    @DisplayName("Se pasa el Pageable al repositorio y se devuelve la página")
    void sePaginaEnElRepositorio() {
        Pageable pageable = PageRequest.of(1, 2);
        Camion camion = new Camion("AAA111", 10.0, 3.0, 1000.0, true);
        when(repoCamiones.findAll(pageable))
                .thenReturn(new PageImpl<>(List.of(camion), pageable, 5));

        Page<CamionDTO> resultado = service.findAll(pageable);

        verify(repoCamiones).findAll(pageable);
        assertThat(resultado.getTotalElements()).isEqualTo(5);
        assertThat(resultado.getContent()).extracting(CamionDTO::getPatente)
                .containsExactly("AAA111");
    }
}
