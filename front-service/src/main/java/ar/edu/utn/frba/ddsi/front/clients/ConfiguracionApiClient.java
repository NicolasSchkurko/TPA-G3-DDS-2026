package ar.edu.utn.frba.ddsi.front.clients;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Cliente hacia los endpoints {@code /api/config} de cada servicio. Cada servicio guarda y
 * valida su propia configuracion; el front solo agrega y muestra.
 */
@Component
public class ConfiguracionApiClient {

    public record ItemConfig(
            String clave,
            String valor,
            String defecto,
            String descripcion,
            String tipo,
            List<String> opciones,
            boolean requiereReinicio) {
    }

    private final RestClient restClient;
    private final String incentivosUrl;
    private final String donacionesUrl;
    private final String notificacionesUrl;
    private final String logisticasUrl;

    public ConfiguracionApiClient(
            RestClient restClient,
            @Value("${servicio.incentivos.url:http://localhost:8082}") String incentivosUrl,
            @Value("${servicio.donaciones.url:http://localhost:8084}") String donacionesUrl,
            @Value("${servicio.notificaciones.url:http://localhost:8083/api}") String notificacionesUrl,
            @Value("${servicio.logisticas.url:http://localhost:8086/api}") String logisticasUrl) {
        this.restClient = restClient;
        this.incentivosUrl = incentivosUrl;
        this.donacionesUrl = donacionesUrl;
        this.notificacionesUrl = notificacionesUrl;
        this.logisticasUrl = logisticasUrl;
    }

    public List<ItemConfig> listar(String servicio) {
        List<ItemConfig> items = restClient.get()
                .uri(url(servicio))
                .retrieve()
                .body(new ParameterizedTypeReference<List<ItemConfig>>() {});
        return items != null ? items : List.of();
    }

    public void guardar(String servicio, Map<String, String> valores) {
        restClient.put()
                .uri(url(servicio))
                .body(valores)
                .retrieve()
                .toBodilessEntity();
    }

    /** Dispara el reinicio administrado del backend (202: sale y Docker lo levanta). */
    public void reiniciar(String servicio) {
        restClient.post()
                .uri(url(servicio) + "/reinicio")
                .retrieve()
                .toBodilessEntity();
    }

    private String url(String servicio) {
        return switch (servicio) {
            case "incentivos" -> incentivosUrl + "/api/config";
            case "donaciones" -> donacionesUrl + "/api/config";
            case "notificaciones" -> notificacionesUrl + "/config";
            case "logisticas" -> logisticasUrl + "/config";
            default -> throw new IllegalArgumentException("Servicio de configuracion desconocido: " + servicio);
        };
    }
}
