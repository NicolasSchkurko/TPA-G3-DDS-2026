package ar.edu.utn.frba.ddsi.notificaciones.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * El {@code RestTemplate} de n8n, con timeouts: la llamada corre en el hilo del {@code @RabbitListener}.
 */
@Configuration
public class RestTemplateConfig {

    @Value("${servicio.n8n.connect-timeout-ms:5000}")
    private int connectTimeoutMs;

    @Value("${servicio.n8n.read-timeout-ms:10000}")
    private int readTimeoutMs;

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        if (connectTimeoutMs <= 0 || readTimeoutMs <= 0) {
            // En HttpURLConnection un timeout 0 significa "sin límite": reintroduciría el cuelgue.
            throw new IllegalStateException(
                    "Los timeouts de n8n tienen que ser positivos: connect=" + connectTimeoutMs
                            + "ms, read=" + readTimeoutMs + "ms.");
        }

        // El HttpClient del JDK mantiene un pool de conexiones keep-alive entre llamadas.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return builder
                .requestFactory(() -> factory)
                // Correlaciona los logs de n8n con este request.
                .additionalInterceptors(new RequestIdInterceptor())
                .build();
    }
}
