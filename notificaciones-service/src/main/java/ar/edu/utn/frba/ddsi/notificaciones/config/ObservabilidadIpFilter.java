package ar.edu.utn.frba.ddsi.notificaciones.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Restringe /actuator/** a Prometheus y al propio contenedor. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ObservabilidadIpFilter extends OncePerRequestFilter {

    private final List<IpAddressMatcher> redes;
    private final List<String> hosts;

    public ObservabilidadIpFilter(
            @Value("${seguridad.observabilidad.ips:127.0.0.1,0:0:0:0:0:0:0:1}") String ipsPermitidas,
            @Value("${seguridad.observabilidad.hosts:prometheus}") String hostsPermitidos) {
        this.redes = Arrays.stream(ipsPermitidas.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .map(IpAddressMatcher::new)
                .toList();
        this.hosts = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .toList();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String origen = request.getRemoteAddr();
        if (redes.stream().anyMatch(red -> red.matches(origen)) || esIpDeHost(origen)) {
            filterChain.doFilter(request, response);
            return;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN,
                "El acceso a métricas está restringido a la red de observabilidad.");
    }

    private boolean esIpDeHost(String origen) {
        for (String host : hosts) {
            try {
                for (InetAddress direccion : InetAddress.getAllByName(host)) {
                    if (direccion.getHostAddress().equals(origen)) {
                        return true;
                    }
                }
            } catch (UnknownHostException ignored) {
                // En local el hostname no resuelve; la allowlist de IPs sigue aplicando.
            }
        }
        return false;
    }
}
