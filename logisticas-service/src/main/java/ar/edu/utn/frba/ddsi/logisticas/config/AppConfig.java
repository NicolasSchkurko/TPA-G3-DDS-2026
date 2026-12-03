package ar.edu.utn.frba.ddsi.logisticas.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class AppConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                // Correlaciona los logs del servicio destino con este request.
                .additionalInterceptors(new RequestIdInterceptor())
                .build();
    }
}
