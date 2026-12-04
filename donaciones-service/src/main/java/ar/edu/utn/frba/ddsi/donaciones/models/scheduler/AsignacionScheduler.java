package ar.edu.utn.frba.ddsi.donaciones.models.scheduler;

import ar.edu.utn.frba.ddsi.donaciones.services.DonacionService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AsignacionScheduler {

    private final DonacionService donacionService;

    public AsignacionScheduler(DonacionService donacionService) {
        this.donacionService = donacionService;
    }

    /** Matchmaking automático; el horario se registra en {@code ConfiguracionJobsConfig}. */
    @Transactional(rollbackFor = Exception.class)
    public void ejecutarAsignacion() {
        donacionService.ejecutarMatchmakingADemanda();
    }
}
