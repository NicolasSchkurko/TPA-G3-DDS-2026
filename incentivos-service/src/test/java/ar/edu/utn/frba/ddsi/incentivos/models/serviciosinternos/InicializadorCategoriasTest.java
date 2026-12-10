package ar.edu.utn.frba.ddsi.incentivos.models.serviciosinternos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.Mision;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.factory.MisionFactory;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.operacion.operaciones.CantidadCoincidencias;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.reglas.AtributoImpacto;
import ar.edu.utn.frba.ddsi.incentivos.models.entities.mision.reglas.Regla;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioCategorias;
import ar.edu.utn.frba.ddsi.incentivos.models.repositories.springrepositories.RepositorioMisiones;
import com.fasterxml.jackson.databind.node.TextNode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InicializadorCategorias")
class InicializadorCategoriasTest {

    private RepositorioCategorias repoCategorias;
    private RepositorioMisiones repoMisiones;
    private InicializadorCategorias inicializador;

    @BeforeEach
    void setUp() {
        repoCategorias = mock(RepositorioCategorias.class);
        repoMisiones = mock(RepositorioMisiones.class);
        inicializador = new InicializadorCategorias(
                repoCategorias,
                repoMisiones,
                mock(MisionFactory.class)
        );
        when(repoCategorias.count()).thenReturn(3L);
    }

    private static Mision misionDonacionesExitosas(String valorEsperado) {
        Regla regla = new Regla(
                null,
                AtributoImpacto.ESTADO,
                new CantidadCoincidencias(1, TextNode.valueOf(valorEsperado))
        );
        return new Mision(
                "Donaciones Exitosas",
                null,
                "Logra 1 donación entregada a una entidad beneficiaria.",
                "Ayuda recibida",
                null,
                null,
                regla
        );
    }

    private static String valorEsperado(Mision mision) {
        CantidadCoincidencias operacion =
                (CantidadCoincidencias) mision.getReglaDeProgreso().getOperacion();
        return operacion.getValorEsperado().asText();
    }

    @Test
    @DisplayName("corrige una base vieja que esperaba RECIBIDA")
    void corrigeLaReglaVieja() {
        Mision mision = misionDonacionesExitosas("RECIBIDA");
        when(repoMisiones.findAll()).thenReturn(List.of(mision));

        inicializador.run();

        assertThat(valorEsperado(mision)).isEqualTo("ENTREGADA");
        verify(repoMisiones).saveAll(anyList());
    }

    @Test
    @DisplayName("no vuelve a guardar si la regla ya espera ENTREGADA")
    void noGuardaSiYaEstaCorregida() {
        Mision mision = misionDonacionesExitosas("ENTREGADA");
        when(repoMisiones.findAll()).thenReturn(List.of(mision));

        inicializador.run();

        assertThat(valorEsperado(mision)).isEqualTo("ENTREGADA");
        verify(repoMisiones, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("no toca una misión creada por un admin, aunque se llame igual")
    void noTocaUnaMisionDeAdmin() {
        Regla regla = new Regla(
                null,
                AtributoImpacto.ESTADO,
                new CantidadCoincidencias(1, TextNode.valueOf("RECIBIDA"))
        );
        Mision mision = new Mision(
                "Donaciones Exitosas",
                UUID.randomUUID(),
                "Regla propia de un admin.",
                "Ayuda recibida",
                null,
                null,
                regla
        );
        when(repoMisiones.findAll()).thenReturn(List.of(mision));

        inicializador.run();

        assertThat(valorEsperado(mision)).isEqualTo("RECIBIDA");
        verify(repoMisiones, never()).saveAll(anyList());
    }
}
