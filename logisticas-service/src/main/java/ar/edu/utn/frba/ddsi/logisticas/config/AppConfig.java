package ar.edu.utn.frba.ddsi.logisticas.config;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class AppConfig {

    @Bean
    public RestTemplate restTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        // Correlaciona los logs del servicio destino con este request.
        restTemplate.setInterceptors(List.of(new RequestIdInterceptor()));
        return restTemplate;
    }
}