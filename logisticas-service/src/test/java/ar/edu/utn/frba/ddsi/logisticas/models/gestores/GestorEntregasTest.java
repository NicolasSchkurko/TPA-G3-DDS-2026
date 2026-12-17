package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.BienesDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.DireccionDTO;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.exceptions.RecursoNoEncontradoException;
import ar.edu.utn.frba.ddsi.logisticas.messaging.PublicadorEventosLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.chofer.Chofer;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.direccion.Ciudad;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.direccion.Direccion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.direccion.Pais;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.direccion.Provincia;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.entidad.Entidad;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.UnidadDeMedida;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioCiudades;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioDirecciones;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioEntidades;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioPaises;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioProvincias;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("GestorEntregas")
class GestorEntregasTest {

    private static final UUID ID_DONACION =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ID_ENTIDAD =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock private RepositorioItemEntrega repoItemEntrega;
    @Mock private RepositorioEntidades repoEntidades;
    @Mock private RepositorioDirecciones repoDirecciones;
    @Mock private RepositorioCiudades repoCiudades;
    @Mock private RepositorioProvincias repoProvincias;
    @Mock private RepositorioPaises repoPaises;
    @Mock private PublicadorEventosLogistica publicadorEventos;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private GestorEntregas gestor;

    @BeforeEach
    void setUp() {
        GestorCatalogoUbicaciones catalogo = new GestorCatalogoUbicaciones(
                repoEntidades, repoDirecciones, repoCiudades, repoProvincias, repoPaises);
        gestor = new GestorEntregas(repoItemEntrega, catalogo, publicadorEventos, objectMapper);

        when(repoItemEntrega.existsById(any())).thenReturn(false);

        Pais pais = new Pais();
        pais.setIdPais("pais-1");
        pais.setNombre("Argentina");

        Provincia provincia = new Provincia();
        provincia.setIdProvincia("provincia-1");
        provincia.setNombre("Buenos Aires");
        provincia.setPais(pais);

        Ciudad ciudad = new Ciudad("CABA", provincia);
        ciudad.setIdCiudad("ciudad-1");

        Direccion direccion = new Direccion();
        direccion.setIdDireccion(UUID.randomUUID());
        direccion.setCiudad(ciudad);

        Entidad entidad = new Entidad(ID_ENTIDAD, direccion);

        when(repoPaises.save(any(Pais.class))).thenReturn(pais);
        when(repoProvincias.save(any(Provincia.class))).thenReturn(provincia);
        when(repoCiudades.save(any(Ciudad.class))).thenReturn(ciudad);
        when(repoDirecciones.save(any(Direccion.class))).thenReturn(direccion);
        when(repoEntidades.save(any(Entidad.class))).thenReturn(entidad);
    }

    private static BienDTO bien(Integer cantidad, String unidad) {
        return new BienDTO(cantidad, unidad, null, null, null, null, null);
    }

    private static EntregaDTO peticion(List<BienDTO> bienes, List<UUID> idsDonaciones) {
        DireccionDTO direccion = new DireccionDTO(ID_ENTIDAD, "Av. Corrientes", "100", 100, 1,
                "A", "CABA", "Buenos Aires", "Argentina");
        return new EntregaDTO(idsDonaciones, bienes, direccion);
    }

    private static EntregaDTO peticionConUnBien() {
        return peticion(List.of(bien(3, "KILOGRAMOS")), List.of(ID_DONACION));
    }

    private ItemEntrega item(EstadoEntrega estado) {
        ItemEntrega item = new ItemEntrega(ID_DONACION, 1, UnidadDeMedida.UNIDADES, null);
        item.setEstado(estado);
        when(repoItemEntrega.findById(ID_DONACION)).thenReturn(Optional.of(item));
        return item;
    }

    private static Camion camion() {
        Camion camion = new Camion("AB123CD", 10.0, 3.0, 1000.0, true);
        camion.setChofer(new Chofer(UUID.randomUUID(), "Juana Chofer", true));
        return camion;
    }

    private EventoLogistica eventoPublicado() {
        ArgumentCaptor<EventoLogistica> captor = ArgumentCaptor.forClass(EventoLogistica.class);
        verify(publicadorEventos, times(1)).publicar(captor.capture());
        return captor.getValue();
    }

    @Nested
    @DisplayName("registro de entregas")
    class Registro {

        @Test
        @DisplayName("Una petición nueva registra el ítem")
        void registraCuandoNoExiste() {
            gestor.registrar(peticionConUnBien());

            verify(repoItemEntrega, times(1)).save(any(ItemEntrega.class));
        }

        @Test
        @DisplayName("El mensaje repetido NO vuelve a guardar el ítem")
        void noVuelveAGuardarSiYaExiste() {
            when(repoItemEntrega.existsById(ID_DONACION)).thenReturn(true);

            gestor.registrar(peticionConUnBien());

            verify(repoItemEntrega, never()).save(any(ItemEntrega.class));
        }

        @Test
        @DisplayName("Una donación con tres bienes resuelve el catálogo una vez, no tres")
        void resuelveElCatalogoUnaVezPorMensaje() {
            EntregaDTO dto = peticion(
                    Arrays.asList(bien(1, "KILOGRAMOS"), bien(2, "LITROS"), bien(3, "UNIDADES")),
                    Arrays.asList(
                            UUID.fromString("33333333-3333-3333-3333-333333333333"),
                            UUID.fromString("44444444-4444-4444-4444-444444444444"),
                            UUID.fromString("55555555-5555-5555-5555-555555555555")));

            gestor.registrar(dto);

            verify(repoItemEntrega, times(3)).save(any(ItemEntrega.class));
            verify(repoDirecciones, times(1)).save(any());
            verify(repoCiudades, times(1)).save(any());
            verify(repoProvincias, times(1)).save(any());
            verify(repoPaises, times(1)).save(any());
            verify(repoEntidades, times(1)).save(any());
        }

        @Test
        @DisplayName("Una donación con un bien repetido y otro nuevo registra solo el nuevo")
        void registraSoloLosBienesNuevos() {
            UUID yaRegistrado = UUID.fromString("66666666-6666-6666-6666-666666666666");
            UUID nuevo = UUID.fromString("77777777-7777-7777-7777-777777777777");

            EntregaDTO dto = peticion(
                    Arrays.asList(bien(1, "KILOGRAMOS"), bien(2, "LITROS")),
                    Arrays.asList(yaRegistrado, nuevo));

            when(repoItemEntrega.existsById(yaRegistrado)).thenReturn(true);
            when(repoItemEntrega.existsById(nuevo)).thenReturn(false);

            gestor.registrar(dto);

            ArgumentCaptor<ItemEntrega> captor = ArgumentCaptor.forClass(ItemEntrega.class);
            verify(repoItemEntrega, times(1)).save(captor.capture());

            assertThat(captor.getValue().getIdDonacion()).isEqualTo(nuevo);
        }

        @Test
        @DisplayName("Todos los ítems se guardan en PENDIENTE")
        void losItemsNuevosNacenEnPendiente() {
            gestor.registrar(peticionConUnBien());

            ArgumentCaptor<ItemEntrega> captor = ArgumentCaptor.forClass(ItemEntrega.class);
            verify(repoItemEntrega).save(captor.capture());

            assertThat(captor.getValue().getEstado()).isEqualTo(EstadoEntrega.PENDIENTE);
            assertThat(captor.getValue().getIdDonacion()).isEqualTo(ID_DONACION);
        }

        @Test
        @DisplayName("Una petición sin entidad beneficiaria se rechaza antes de escribir")
        void rechazaPeticionIncompleta() {
            EntregaDTO dto = peticionConUnBien();
            dto.setEntidadBeneficiaria(null);

            assertThatThrownBy(() -> gestor.registrar(dto))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("entidad beneficiaria");

            verify(repoItemEntrega, never()).save(any());
            verify(repoDirecciones, never()).save(any());
        }

        @Test
        @DisplayName("Si la cantidad de bienes no coincide con la de donaciones, se rechaza")
        void rechazaCantidadesDesalineadas() {
            EntregaDTO dto = peticionConUnBien();
            dto.setDonacionResumen(new BienesDTO(
                    Arrays.asList(ID_DONACION, UUID.randomUUID()),
                    List.of(bien(3, "KILOGRAMOS"))));

            assertThatThrownBy(() -> gestor.registrar(dto))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("no coincide");

            verify(repoItemEntrega, never()).save(any());
        }
    }

    @Nested
    @DisplayName("transiciones del ciclo de entrega")
    class Transiciones {

        @Test
        @DisplayName("Iniciar entrega pasa de PENDIENTE a EN_CAMINO y publica el evento")
        void iniciarEntregaPasaAEnCamino() {
            ItemEntrega item = item(EstadoEntrega.PENDIENTE);

            gestor.iniciarEntrega(ID_DONACION);

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.EN_CAMINO);
            assertThat(item.getEventos()).singleElement()
                    .extracting(EventoLogistica::getTipoEvento)
                    .isEqualTo("ENTREGA_EN_CAMINO");
            verify(repoItemEntrega).save(item);
            EventoLogistica evento = eventoPublicado();
            assertThat(evento.getTipoEvento()).isEqualTo("ENTREGA_EN_CAMINO");
            assertThat(evento.getReferenciaId()).isEqualTo(ID_DONACION.toString());
        }

        @Test
        @DisplayName("No se puede iniciar una entrega que no está PENDIENTE")
        void iniciarEntregaRequierePendiente() {
            ItemEntrega item = item(EstadoEntrega.EN_CAMINO);

            assertThatThrownBy(() -> gestor.iniciarEntrega(ID_DONACION))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("entrega pendiente");

            verify(repoItemEntrega, never()).save(any());
            verify(publicadorEventos, never()).publicar(any());
        }

        @Test
        @DisplayName("Una donación inexistente tira RecursoNoEncontrado")
        void donacionInexistente() {
            when(repoItemEntrega.findById(ID_DONACION)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> gestor.iniciarEntrega(ID_DONACION))
                    .isInstanceOf(RecursoNoEncontradoException.class)
                    .hasMessageContaining("Donación no encontrada");
        }

        @Test
        @DisplayName("Confirmar recepción pasa de EN_CAMINO a RECIBIDA con foto")
        void confirmarRecepcion() {
            ItemEntrega item = item(EstadoEntrega.EN_CAMINO);

            gestor.confirmarRecepcion(ID_DONACION, "http://recepcion.jpg");

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.RECIBIDA);
            assertThat(item.getFotoRecepcion()).isEqualTo("http://recepcion.jpg");
            verify(repoItemEntrega).save(item);
            EventoLogistica evento = eventoPublicado();
            assertThat(evento.getTipoEvento()).isEqualTo("RECEPCION_CONFIRMADA");
            assertThat(evento.getReferenciaId()).isEqualTo(ID_DONACION.toString());
        }

        @Test
        @DisplayName("Confirmar recepción exige que la entrega esté EN_CAMINO")
        void confirmarRecepcionRequiereEnCamino() {
            item(EstadoEntrega.PENDIENTE);

            assertThatThrownBy(() -> gestor.confirmarRecepcion(ID_DONACION, "http://foto"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no está en camino");

            verify(repoItemEntrega, never()).save(any());
            verify(publicadorEventos, never()).publicar(any());
        }

        @Test
        @DisplayName("Confirmar recepción exige foto")
        void confirmarRecepcionExigeFoto() {
            item(EstadoEntrega.EN_CAMINO);

            assertThatThrownBy(() -> gestor.confirmarRecepcion(ID_DONACION, " "))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("foto");
        }

        @Test
        @DisplayName("Confirmar entrega pasa de RECIBIDA a ENTREGADA y arma el payload con el camión")
        void confirmarEntrega() throws Exception {
            ItemEntrega item = item(EstadoEntrega.RECIBIDA);

            gestor.confirmar(ID_DONACION, "http://foto.jpg", camion());

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.ENTREGADA);
            assertThat(item.getFotoComprobante()).isEqualTo("http://foto.jpg");
            verify(repoItemEntrega).save(item);
            EventoLogistica evento = eventoPublicado();
            assertThat(evento.getTipoEvento()).isEqualTo("ENTREGA_CONFIRMADA");
            JsonNode payload = objectMapper.readTree(evento.getPayloadJson());
            assertThat(payload.get("patenteCamion").asText()).isEqualTo("AB123CD");
            assertThat(payload.get("nombreChofer").asText()).isEqualTo("Juana Chofer");
        }

        @Test
        @DisplayName("Confirmar exige foto")
        void confirmarExigeFoto() {
            item(EstadoEntrega.RECIBIDA);

            assertThatThrownBy(() -> gestor.confirmar(ID_DONACION, " ", camion()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("foto");
        }

        @Test
        @DisplayName("Confirmar exige recepción previa")
        void confirmarRequiereRecepcion() {
            item(EstadoEntrega.EN_CAMINO);

            assertThatThrownBy(() -> gestor.confirmar(ID_DONACION, "http://foto.jpg", camion()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("confirmar la recepción");
        }

        @Test
        @DisplayName("Marcar fallida pasa de EN_CAMINO a NO_RECIBIDA con justificación y payload")
        void marcarFallida() throws Exception {
            ItemEntrega item = item(EstadoEntrega.EN_CAMINO);

            gestor.marcarFallida(ID_DONACION, "dirección cerrada", camion());

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.NO_RECIBIDA);
            verify(repoItemEntrega).save(item);
            EventoLogistica evento = eventoPublicado();
            assertThat(evento.getTipoEvento()).isEqualTo("ENTREGA_FALLIDA");
            assertThat(evento.getJustificacion()).isEqualTo("dirección cerrada");
            JsonNode payload = objectMapper.readTree(evento.getPayloadJson());
            assertThat(payload.get("patenteCamion").asText()).isEqualTo("AB123CD");
        }

        @Test
        @DisplayName("Marcar fallida exige justificación")
        void fallidaExigeJustificacion() {
            item(EstadoEntrega.EN_CAMINO);

            assertThatThrownBy(() -> gestor.marcarFallida(ID_DONACION, null, camion()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("justificar");
        }

        @Test
        @DisplayName("Marcar fallida exige que la entrega esté EN_CAMINO")
        void fallidaRequiereEnCamino() {
            item(EstadoEntrega.PENDIENTE);

            assertThatThrownBy(() -> gestor.marcarFallida(ID_DONACION, "motivo", camion()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no está en camino");
        }

        @Test
        @DisplayName("Reingreso falla si el ítem está ENTREGADA")
        void reingresoFallaSiEntregada() {
            item(EstadoEntrega.ENTREGADA);

            assertThatThrownBy(() -> gestor.reingresar(ID_DONACION))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("NO_RECIBIDA");

            verify(publicadorEventos, never()).publicar(any());
        }

        @Test
        @DisplayName("Reingreso falla si el ítem está EN_CAMINO")
        void reingresoFallaSiEnCamino() {
            item(EstadoEntrega.EN_CAMINO);

            assertThatThrownBy(() -> gestor.reingresar(ID_DONACION))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("NO_RECIBIDA");

            verify(publicadorEventos, never()).publicar(any());
        }

        @Test
        @DisplayName("Reingreso exitoso si el ítem está NO_RECIBIDA, guardando y publicando una sola vez")
        void reingresoExitosoSiNoRecibida() {
            ItemEntrega item = item(EstadoEntrega.NO_RECIBIDA);

            gestor.reingresar(ID_DONACION);

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.PENDIENTE);
            verify(repoItemEntrega, times(1)).save(item);
            EventoLogistica evento = eventoPublicado();
            assertThat(evento.getTipoEvento()).isEqualTo("REINGRESO_DEPOSITO");
            assertThat(evento.getReferenciaId()).isEqualTo(ID_DONACION.toString());
        }

        @Test
        @DisplayName("Reingreso a depósito desde la ruta acepta EN_CAMINO y NO_RECIBIDA")
        void reingresoADepositoDesdeRuta() {
            ItemEntrega item = new ItemEntrega(ID_DONACION, 1, UnidadDeMedida.UNIDADES, null);
            item.setEstado(EstadoEntrega.EN_CAMINO);

            gestor.reingresarADeposito(item);

            assertThat(item.getEstado()).isEqualTo(EstadoEntrega.PENDIENTE);
            verify(repoItemEntrega).save(item);
            assertThat(eventoPublicado().getTipoEvento()).isEqualTo("REINGRESO_DEPOSITO");
        }

        @Test
        @DisplayName("Reingreso a depósito desde la ruta rechaza estados ya cerrados")
        void reingresoADepositoRechazaEntregada() {
            ItemEntrega item = new ItemEntrega(ID_DONACION, 1, UnidadDeMedida.UNIDADES, null);
            item.setEstado(EstadoEntrega.ENTREGADA);

            assertThatThrownBy(() -> gestor.reingresarADeposito(item))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no está en camino ni no recibida");

            verify(repoItemEntrega, never()).save(any());
        }

        @Test
        @DisplayName("El ítem conserva solo el último evento")
        void elItemConservaSoloElUltimoEvento() {
            ItemEntrega item = item(EstadoEntrega.RECIBIDA);
            item.getEventos().add(new EventoLogistica(
                    "EVENTO_VIEJO", ID_DONACION.toString(), java.time.LocalDateTime.now(), null));

            gestor.confirmar(ID_DONACION, "http://foto.jpg", camion());

            assertThat(item.getEventos()).singleElement()
                    .extracting(EventoLogistica::getTipoEvento)
                    .isEqualTo("ENTREGA_CONFIRMADA");
        }

        @Test
        @DisplayName("Un ítem con eventos null (leído de Mongo) no rompe al guardar el último")
        void elItemConEventosNullNoRompe() {
            ItemEntrega item = item(EstadoEntrega.RECIBIDA);
            item.setEventos(null);

            gestor.confirmar(ID_DONACION, "http://foto.jpg", camion());

            assertThat(item.getEventos()).singleElement()
                    .extracting(EventoLogistica::getTipoEvento)
                    .isEqualTo("ENTREGA_CONFIRMADA");
        }

        @Test
        @DisplayName("El payload tolera camión o chofer ausentes")
        void elPayloadToleraCamionAusente() throws Exception {
            ItemEntrega item = item(EstadoEntrega.RECIBIDA);

            gestor.confirmar(ID_DONACION, "http://foto.jpg", null);

            JsonNode payload = objectMapper.readTree(eventoPublicado().getPayloadJson());
            assertThat(payload.get("patenteCamion").isNull()).isTrue();
            assertThat(payload.get("nombreChofer").isNull()).isTrue();
        }
    }
}
