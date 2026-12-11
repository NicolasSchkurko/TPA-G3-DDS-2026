package ar.edu.utn.frba.ddsi.front.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final ChoferTerminosInterceptor choferTerminosInterceptor;

    public WebConfig(ChoferTerminosInterceptor choferTerminosInterceptor) {
        this.choferTerminosInterceptor = choferTerminosInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(choferTerminosInterceptor)
                .addPathPatterns("/chofer", "/chofer/**")
                .excludePathPatterns(ChoferTerminosInterceptor.RUTA_ACEPTACION);
    }
}
