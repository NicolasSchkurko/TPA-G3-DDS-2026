package ar.edu.utn.frba.ddsi.incentivos.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.autoconfigure.security.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

/**
 * Cadena exclusiva para /actuator/**. La cadena principal del servicio queda en @Order(2) y
 * sigue aplicando al resto de las rutas. Solo Prometheus y el propio contenedor leen las métricas.
 */
@Configuration
public class ObservabilidadSecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain actuatorSecurityFilterChain(
            HttpSecurity http,
            @Value("${seguridad.observabilidad.ips:127.0.0.1,0:0:0:0:0:0:0:1}") String ipsPermitidas,
            @Value("${seguridad.observabilidad.hosts:prometheus}") String hostsPermitidos)
            throws Exception {
        AuthorizationManager<RequestAuthorizationContext> acl =
                aclObservabilidad(ipsPermitidas, hostsPermitidos);
        http
                .securityMatcher(EndpointRequest.toAnyEndpoint())
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().access(acl));
        return http.build();
    }

    private static AuthorizationManager<RequestAuthorizationContext> aclObservabilidad(
            String ipsPermitidas, String hostsPermitidos) {
        List<IpAddressMatcher> redes = Arrays.stream(ipsPermitidas.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .map(IpAddressMatcher::new)
                .toList();
        List<String> hosts = Arrays.stream(hostsPermitidos.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .toList();
        return (authentication, context) -> {
            String origen = context.getRequest().getRemoteAddr();
            boolean permitida = redes.stream().anyMatch(red -> red.matches(origen))
                    || esIpDeHost(origen, hosts);
            return new AuthorizationDecision(permitida);
        };
    }

    private static boolean esIpDeHost(String origen, List<String> hosts) {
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
