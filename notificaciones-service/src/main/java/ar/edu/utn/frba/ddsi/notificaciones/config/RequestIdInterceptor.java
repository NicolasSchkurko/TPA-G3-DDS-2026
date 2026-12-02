package ar.edu.utn.frba.ddsi.notificaciones.config;

import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * Propaga el requestId del hilo actual a las llamadas HTTP salientes, para que el
 * servicio destino pueda correlacionar sus logs con el request original.
 */
public class RequestIdInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        String id = MDC.get(RequestIdFilter.MDC_KEY);
        if (id != null && !id.isBlank()) {
            request.getHeaders().set(RequestIdFilter.HEADER, id);
        }
        return execution.execute(request, body);
    }
}
