package ar.edu.utn.frba.ddsi.donaciones.config;

import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorIncentivos;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorOutbox;
import ar.edu.utn.frba.ddsi.donaciones.models.scheduler.ActividadDonanteScheduler;
import ar.edu.utn.frba.ddsi.donaciones.models.scheduler.AsignacionScheduler;
import ar.edu.utn.frba.ddsi.donaciones.models.scheduler.GeocodingScheduler;
import ar.edu.utn.frba.ddsi.donaciones.services.configuracion.ConfiguracionService;
import java.time.Duration;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

/**
 * Programa los jobs de donaciones con los horarios guardados en la configuracion (o su
 * default). Un cambio de horario se aplica al reiniciar el servicio.
 */
@Configuration
public class ConfiguracionJobsConfig {

    @Bean
    ApplicationRunner programarJobsDeDonaciones(
            TaskScheduler scheduler,
            ConfiguracionService configuracion,
            AsignacionScheduler asignacion,
            ActividadDonanteScheduler actividad,
            GeocodingScheduler geocoding,
            GestorIncentivos gestorIncentivos,
            GestorOutbox gestorOutbox) {
        return args -> {
            scheduler.schedule(asignacion::ejecutarAsignacion,
                    new CronTrigger(configuracion.obtener(
                            ConfiguracionService.ASIGNACION_CRON, "0 0 */2 * * ?")));
            scheduler.schedule(
                    () -> actividad.revisarActividadDonantes(
                            configuracion.entero(ConfiguracionService.INACTIVIDAD_DIAS, 20)),
                    new CronTrigger(configuracion.obtener(
                            ConfiguracionService.ACTIVIDAD_CRON, "0 0 0 * * ?")));
            scheduler.schedule(geocoding::geocodificarPendientes,
                    new CronTrigger(configuracion.obtener(
                            ConfiguracionService.GEOCODING_CRON, "0 30 0 * * ?")));

            long intervaloOutbox = configuracion.entero(
                    ConfiguracionService.OUTBOX_INCENTIVOS_INTERVALO, 30000);
            scheduler.scheduleWithFixedDelay(gestorIncentivos::procesarPendientes,
                    java.time.Instant.now().plusSeconds(10), Duration.ofMillis(intervaloOutbox));

            long intervaloPublicaciones = configuracion.entero(
                    ConfiguracionService.OUTBOX_PUBLICACIONES_INTERVALO, 30000);
            scheduler.scheduleWithFixedDelay(gestorOutbox::procesarPendientes,
                    java.time.Instant.now().plusSeconds(15), Duration.ofMillis(intervaloPublicaciones));
        };
    }
}
