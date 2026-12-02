package ar.edu.utn.frba.ddsi.donaciones.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.FilterChain;
import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestIdCorrelationTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @AfterEach
    void limpiarMdc() {
        MDC.clear();
    }

    @Test
    void reusaElHeaderValidoYLoDevuelveEnLaRespuesta() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER, "abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> vistoPorElRestoDeLaCadena = new AtomicReference<>();

        FilterChain cadena = (req, res) ->
                vistoPorElRestoDeLaCadena.set(MDC.get(RequestIdFilter.MDC_KEY));
        filter.doFilter(request, response, cadena);

        assertThat(vistoPorElRestoDeLaCadena.get()).isEqualTo("abc-123");
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("abc-123");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void reemplazaUnHeaderInvalidoEnLugarDePropagarlo() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequestIdFilter.HEADER, "malo\ninyectado");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        String generado = response.getHeader(RequestIdFilter.HEADER);
        assertThat(generado).isNotNull().doesNotContain("\n").isNotEqualTo("malo\ninyectado");
    }

    @Test
    void elInterceptorPropagaElRequestIdDelMdc() throws Exception {
        MDC.put(RequestIdFilter.MDC_KEY, "trace-1");
        MockClientHttpRequest request =
                new MockClientHttpRequest(HttpMethod.GET, URI.create("http://servicio/api"));

        new RequestIdInterceptor().intercept(request, new byte[0],
                (req, body) -> new MockClientHttpResponse(new byte[0], HttpStatus.OK));

        assertThat(request.getHeaders().getFirst(RequestIdFilter.HEADER)).isEqualTo("trace-1");
    }
}
