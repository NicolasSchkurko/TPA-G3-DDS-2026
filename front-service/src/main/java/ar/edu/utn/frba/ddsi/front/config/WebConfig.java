package ar.edu.utn.frba.ddsi.front.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final TerminosAceptacionInterceptor terminosAceptacionInterceptor;

    public WebConfig(TerminosAceptacionInterceptor terminosAceptacionInterceptor) {
        this.terminosAceptacionInterceptor = terminosAceptacionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(terminosAceptacionInterceptor)
                // Portales de cada rol y páginas privadas compartidas.
                .addPathPatterns(
                        "/admin", "/admin/**",
                        "/chofer", "/chofer/**",
                        "/donante", "/donante/**",
                        "/entidad", "/entidad/**",
                        "/panel",
                        "/perfil",
                        "/realizar-donacion",
                        "/notificaciones", "/notificaciones/**",
                        "/cuenta", "/cuenta/**",
                        "/rol/**")
                .excludePathPatterns(TerminosAceptacionInterceptor.RUTA_ACEPTACION);
    }
}
