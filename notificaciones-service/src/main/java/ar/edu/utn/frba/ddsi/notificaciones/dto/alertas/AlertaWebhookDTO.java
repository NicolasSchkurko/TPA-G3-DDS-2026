package ar.edu.utn.frba.ddsi.notificaciones.dto.alertas;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

/**
 * Payload que manda Alertmanager a un contact point de tipo webhook.
 * Solo se modelan los campos que se usan; el resto se ignora.
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class AlertaWebhookDTO {

    private String version;
    private String status;
    private String receiver;
    private String groupKey;
    private String externalURL;

    private List<Alerta> alerts = List.of();

    @Getter
    @Setter
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Alerta {
        private String status;
        private String fingerprint;
        private String startsAt;
        private String endsAt;
        private Map<String, String> labels = Map.of();
        private Map<String, String> annotations = Map.of();

        public String label(String clave) {
            String valor = labels.get(clave);
            return valor == null || valor.isBlank() ? "-" : valor;
        }

        public String annotation(String clave) {
            String valor = annotations.get(clave);
            return valor == null || valor.isBlank() ? "-" : valor;
        }
    }
}
