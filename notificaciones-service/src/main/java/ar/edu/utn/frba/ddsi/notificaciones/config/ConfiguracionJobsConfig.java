package ar.edu.utn.frba.ddsi.notificaciones.config;

import ar.edu.utn.frba.ddsi.notificaciones.scheduler.ReintentoNotificacionesScheduler;
import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ConfiguracionService;
import java.time.Duration;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;

/**
 * Programa el reintento de notificaciones con el intervalo guardado en la configuracion.
 * El cambio de intervalo se aplica al reiniciar el servicio.
 */
@Configuration
public class ConfiguracionJobsConfig {

    @Bean
    ApplicationRunner programarReintentoDeNotificaciones(
            TaskScheduler scheduler,
            ConfiguracionService configuracion,
            ReintentoNotificacionesScheduler reintento) {
        return args -> {
            long intervalo = configuracion.entero(ConfiguracionService.REINTENTO_INTERVALO, 300000);
            scheduler.scheduleWithFixedDelay(reintento::reintentarPendientesAntiguas,
                    java.time.Instant.now().plusSeconds(60), Duration.ofMillis(intervalo));
        };
    }
}
