package ar.edu.utn.frba.ddsi.front.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * Clientes HTTP del front. Se construyen con los builders auto-configurados de Boot
 * para que hereden la observabilidad (spans cliente + propagacion del trace context).
 */
@Configuration
public class WebClientConfig {

    @Bean
    public RestClient restClient(RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return builder
                .requestFactory(factory)
                // Correlaciona los logs del backend con este request.
                .requestInterceptor(new RequestIdInterceptor())
                .build();
    }

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return builder
                .requestFactory(() -> factory)
                // Correlaciona los logs del backend con este request.
                .additionalInterceptors(new RequestIdInterceptor())
                .build();
    }
}
