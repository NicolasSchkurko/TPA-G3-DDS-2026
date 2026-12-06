package ar.edu.utn.frba.ddsi.notificaciones.clients;

import ar.edu.utn.frba.ddsi.notificaciones.dto.n8n.NotificacionPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class N8nClient {

    private static final Logger log = LoggerFactory.getLogger(N8nClient.class);

    @Value("${servicio.n8n.url}")
    private String n8nUrl;

    /** Token opcional del webhook (defensa en profundidad; vacío = sin header). */
    @Value("${servicio.n8n.token:}")
    private String n8nToken;

    private final RestTemplate restTemplate;

    public N8nClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public void enviarNotificacion(NotificacionPayload payload) {
        String asunto = payload.getMensaje() != null ? payload.getMensaje().getAsunto() : null;
        String cuerpo = payload.getMensaje() != null ? payload.getMensaje().getCuerpo() : null;

        log.info("[N8N] -> POST {} | canal={} | destino={} | asunto={} | cuerpo={} chars",
                n8nUrl, payload.getCanal(), payload.getDireccionContacto(), asunto,
                cuerpo != null ? cuerpo.length() : 0);
        if (log.isDebugEnabled()) {
            log.debug("[N8N] cuerpo={}", cuerpo);
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (n8nToken != null && !n8nToken.isBlank()) {
                headers.set("X-Webhook-Token", n8nToken);
            }
            ResponseEntity<Void> respuesta = restTemplate.postForEntity(
                    n8nUrl, new HttpEntity<>(payload, headers), Void.class);
            log.info("[N8N] <- OK {} | canal={} | destino={}",
                    respuesta.getStatusCode(), payload.getCanal(), payload.getDireccionContacto());
        } catch (RestClientException error) {
            log.error("[N8N] <- ERROR llamando a {} | canal={} | destino={}: {}",
                    n8nUrl, payload.getCanal(), payload.getDireccionContacto(), error.getMessage(), error);
            throw error;
        }
    }
}
