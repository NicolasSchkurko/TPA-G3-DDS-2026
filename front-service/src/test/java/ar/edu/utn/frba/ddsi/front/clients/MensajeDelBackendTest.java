package ar.edu.utn.frba.ddsi.front.clients;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class MensajeDelBackendTest {

    private static HttpClientErrorException error400(String cuerpo) {
        return HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "Bad Request", null,
                cuerpo.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    @Test
    void tomaElMensajeDelJsonDeError() {
        assertThat(MensajeDelBackend.de(error400(
                "{\"mensaje\":\"No encontramos la dirección «Calle 1» en el mapa.\",\"codigoEstado\":400}")))
                .contains("No encontramos la dirección «Calle 1» en el mapa.");
    }

    @Test
    void aceptaTextoPlanoCorto() {
        assertThat(MensajeDelBackend.de(error400("El CUIT ya está registrado"))).contains("El CUIT ya está registrado");
    }

    @Test
    void ignoraErroresDelServidorYCuerposSinMensaje() {
        assertThat(MensajeDelBackend.de(HttpServerErrorException.create(HttpStatus.INTERNAL_SERVER_ERROR,
                "Error", null, "boom".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8))).isEmpty();
        assertThat(MensajeDelBackend.de(error400("{\"codigoEstado\":400}"))).isEmpty();
    }
}
