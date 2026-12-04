package ar.edu.utn.frba.ddsi.incentivos.config;

import ar.edu.utn.frba.ddsi.incentivos.clients.N8nClient;
import ar.edu.utn.frba.ddsi.incentivos.clients.NotificacionClient;
import ar.edu.utn.frba.ddsi.incentivos.models.ServiciosInternos.scheduler.MisionesScheduler;
import ar.edu.utn.frba.ddsi.incentivos.models.ServiciosInternos.scheduler.RankingScheduler;
import ar.edu.utn.frba.ddsi.incentivos.services.configuracion.ConfiguracionService;
import java.time.Duration;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

/**
 * Programa los jobs con los horarios guardados en la configuracion (o su default). Un cambio
 * de horario se aplica al reiniciar el servicio, igual que cualquier propiedad de arranque.
 */
@Configuration
public class ConfiguracionJobsConfig {

    @Bean
    ApplicationRunner programarJobsDeIncentivos(
            TaskScheduler scheduler,
            ConfiguracionService configuracion,
            MisionesScheduler misiones,
            RankingScheduler rankings,
            NotificacionClient notificacionClient,
            N8nClient n8nClient) {
        return args -> {
            scheduler.schedule(misiones::evaluarProgresosConstantes,
                    new CronTrigger(configuracion.obtener(ConfiguracionService.MISIONES_CRON, "0 0 0 * * ?")));
            scheduler.schedule(rankings::ejecutarRankingMensual,
                    new CronTrigger(configuracion.obtener(ConfiguracionService.RANKINGS_CRON, "0 5 0 1 * ?")));

            long intervaloNotificaciones = configuracion.entero(
                    ConfiguracionService.OUTBOX_NOTIFICACIONES_INTERVALO, 30000);
            scheduler.scheduleWithFixedDelay(notificacionClient::procesarNotificacionesPendientes,
                    java.time.Instant.now().plusSeconds(10), Duration.ofMillis(intervaloNotificaciones));

            long intervaloN8n = configuracion.entero(ConfiguracionService.OUTBOX_N8N_INTERVALO, 30000);
            scheduler.scheduleWithFixedDelay(n8nClient::procesarPendientes,
                    java.time.Instant.now().plusSeconds(5), Duration.ofMillis(intervaloN8n));
        };
    }
}
