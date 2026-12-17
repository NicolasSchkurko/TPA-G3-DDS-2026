package ar.edu.utn.frba.ddsi.logisticas.models.gestores;

import ar.edu.utn.frba.ddsi.logisticas.messaging.PublicadorEventosLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.camion.Camion;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.eventologistica.EventoLogistica;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.EstadoEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.ItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.itementrega.UnidadDeMedida;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.parada.Parada;
import ar.edu.utn.frba.ddsi.logisticas.models.entities.ruta.Ruta;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioItemEntrega;
import ar.edu.utn.frba.ddsi.logisticas.models.repositories.RepositorioRutas;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("GestorRutas")
class GestorRutasTest {

    private static final UUID ID_DONACION_A =
            UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ID_DONACION_B =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock private RepositorioRutas repoRutas;
    @Mock private RepositorioItemEntrega repoItemEntrega;
    @Mock private PublicadorEventosLogistica publicadorEventos;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private GestorRutas gestor() {
        return new GestorRutas(repoRutas, repoItemEntrega, publicadorEventos, objectMapper);
    }

    private static ItemEntrega item(UUID id) {
        return new ItemEntrega(id, 1, UnidadDeMedida.UNIDADES, null);
    }

    private static Ruta rutaVacia() {
        Ruta ruta = new Ruta(new Camion("AB123CD", 10.0, 3.0, 1000.0, true));
        ruta.setIdRuta(UUID.fromString("33333333-3333-3333-3333-333333333333"));
        return ruta;
    }

    private static Ruta rutaCon(ItemEntrega... items) {
        Ruta ruta = rutaVacia();

        Parada parada = new Parada();
        for (ItemEntrega item : items) {
            parada.agregarItem(item);
        }
        ruta.getParadas().add(parada);

        return ruta;
    }

    @Test
    @DisplayName("prepararInicioDeRuta arma la URL de seguimiento del front")
    void armaLaUrlDeSeguimiento() {
        Ruta ruta = rutaVacia();

        gestor().prepararInicioDeRuta(ruta);

        assertThat(ruta.getUrlSeguimiento())
                .isEqualTo("http://localhost:8080/seguimiento/" + ruta.getIdRuta());
    }

    @Test
    @DisplayName("Publica un solo INICIO_RUTA con la referencia de la ruta y el payload")
    void publicaUnSoloInicioDeRuta() throws Exception {
        ItemEntrega primero = item(ID_DONACION_A);
        ItemEntrega segundo = item(ID_DONACION_B);
        Ruta ruta = rutaCon(primero, segundo);

        gestor().prepararInicioDeRuta(ruta);

        ArgumentCaptor<EventoLogistica> captor = ArgumentCaptor.forClass(EventoLogistica.class);
        verify(publicadorEventos, times(1)).publicar(captor.capture());

        EventoLogistica evento = captor.getValue();
        assertThat(evento.getTipoEvento()).isEqualTo("INICIO_RUTA");
        assertThat(evento.getReferenciaId()).isEqualTo(ruta.getIdRuta().toString());

        JsonNode payload = objectMapper.readTree(evento.getPayloadJson());
        assertThat(payload.get("urlRuta").asText()).isEqualTo(ruta.getUrlSeguimiento());
        assertThat(payload.get("items")).extracting(JsonNode::asText)
                .containsExactly(ID_DONACION_A.toString(), ID_DONACION_B.toString());
    }

    @Test
    @DisplayName("El INICIO_RUTA no se mete en los ítems ni cambia su estado")
    void elInicioDeRutaNoTocaLosItems() {
        ItemEntrega item = item(ID_DONACION_A);
        item.setEstado(EstadoEntrega.PENDIENTE);

        gestor().prepararInicioDeRuta(rutaCon(item));

        assertThat(item.getEventos()).isEmpty();
        assertThat(item.getEstado()).isEqualTo(EstadoEntrega.PENDIENTE);
    }

    @Test
    @DisplayName("Una ruta sin ítems publica su inicio igual, una sola vez")
    void unaRutaSinItemsPublicaUnSoloInicio() {
        Ruta ruta = rutaVacia();

        gestor().prepararInicioDeRuta(ruta);

        verify(publicadorEventos, times(1)).publicar(org.mockito.ArgumentMatchers.any(EventoLogistica.class));
    }
}
