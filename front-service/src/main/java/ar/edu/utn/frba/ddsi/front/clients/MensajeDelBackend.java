package ar.edu.utn.frba.ddsi.front.clients;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestClientResponseException;

import java.util.Optional;

/** Extrae el mensaje legible que devuelven los servicios al rechazar un pedido. Los servicios responden los
 * 400 como {"mensaje": "...", "codigoEstado": 400}. */
public final class MensajeDelBackend {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int LARGO_MAXIMO = 300;

    private MensajeDelBackend() {
    }

    /** Mensaje del cuerpo de un 4xx, si vino uno corto y legible. */
    public static Optional<String> de(RestClientResponseException error) {
        if (error == null || !error.getStatusCode().is4xxClientError()) {
            return Optional.empty();
        }
        String cuerpo = error.getResponseBodyAsString().trim();
        if (cuerpo.isEmpty()) {
            return Optional.empty();
        }
        if (cuerpo.startsWith("{")) {
            try {
                JsonNode nodo = JSON.readTree(cuerpo);
                for (String campo : new String[]{"mensaje", "message", "error", "detail"}) {
                    JsonNode valor = nodo.get(campo);
                    if (valor != null && valor.isTextual() && !valor.asText().isBlank()) {
                        return corto(valor.asText().trim());
                    }
                }
            } catch (Exception ignorado) {
                return Optional.empty();
            }
            return Optional.empty();
        }
        return corto(cuerpo);
    }

    private static Optional<String> corto(String texto) {
        return texto.length() <= LARGO_MAXIMO ? Optional.of(texto) : Optional.empty();
    }
}
