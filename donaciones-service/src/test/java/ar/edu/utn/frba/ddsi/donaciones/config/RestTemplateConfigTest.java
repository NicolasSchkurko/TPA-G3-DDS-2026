package ar.edu.utn.frba.ddsi.donaciones.config;

import ar.edu.utn.frba.ddsi.donaciones.DonacionesServiceApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.InterceptingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Field;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class RestTemplateConfigTest {

    @Test
    @DisplayName("Punto 49: El bean RestTemplate configura connectTimeout y readTimeout")
    void restTemplate_configuraTimeoutsCorrectamente() throws Exception {
        DonacionesServiceApplication app = new DonacionesServiceApplication();
        RestTemplate restTemplate = app.restTemplate(new RestTemplateBuilder(), 3, 7);

        assertNotNull(restTemplate);

        // Con interceptores, Spring envuelve la factory real en una InterceptingClientHttpRequestFactory.
        ClientHttpRequestFactory requestFactory = restTemplate.getRequestFactory();
        if (requestFactory instanceof InterceptingClientHttpRequestFactory) {
            // La factory real queda en un campo privado del wrapper.
            requestFactory = (ClientHttpRequestFactory)
                    ReflectionTestUtils.getField(requestFactory, "requestFactory");
        }
        assertInstanceOf(JdkClientHttpRequestFactory.class, requestFactory);

        assertEquals(1, restTemplate.getInterceptors().size());
        assertInstanceOf(RequestIdInterceptor.class, restTemplate.getInterceptors().get(0));

        JdkClientHttpRequestFactory factory = (JdkClientHttpRequestFactory) requestFactory;

        // Verificar readTimeout por reflexión en JdkClientHttpRequestFactory
        Field readTimeoutField = JdkClientHttpRequestFactory.class.getDeclaredField("readTimeout");
        readTimeoutField.setAccessible(true);
        Duration readTimeout = (Duration) readTimeoutField.get(factory);
        assertEquals(Duration.ofSeconds(7), readTimeout);

        // Verificar connectTimeout en HttpClient
        Field httpClientField = JdkClientHttpRequestFactory.class.getDeclaredField("httpClient");
        httpClientField.setAccessible(true);
        HttpClient httpClient = (HttpClient) httpClientField.get(factory);
        Optional<Duration> connectTimeout = httpClient.connectTimeout();
        assertTrue(connectTimeout.isPresent());
        assertEquals(Duration.ofSeconds(3), connectTimeout.get());
    }
}
