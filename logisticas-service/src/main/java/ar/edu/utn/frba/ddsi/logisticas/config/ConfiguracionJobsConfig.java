package ar.edu.utn.frba.ddsi.logisticas.config;

import ar.edu.utn.frba.ddsi.logisticas.scheduler.PlanificadorDeRutasScheduler;
import ar.edu.utn.frba.ddsi.logisticas.services.configuracion.ConfiguracionService;
import java.util.TimeZone;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

/**
 * Programa la planificacion automatica con el horario guardado en la configuracion.
 * El cambio de horario se aplica al reiniciar el servicio.
 */
@Configuration
public class ConfiguracionJobsConfig {

    @Bean
    ApplicationRunner programarPlanificacionDeRutas(
            TaskScheduler scheduler,
            ConfiguracionService configuracion,
            PlanificadorDeRutasScheduler planificador) {
        return args -> {
            String cron = configuracion.obtener(ConfiguracionService.RUTAS_CRON, "0 0 2 * * ?");
            scheduler.schedule(planificador::iniciarPlanificacionAutomatica,
                    new CronTrigger(cron, TimeZone.getTimeZone(PlanificadorDeRutasScheduler.ZONA_PLANIFICACION)));
        };
    }
}
