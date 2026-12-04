package ar.edu.utn.frba.ddsi.donaciones.models.scheduler;

import ar.edu.utn.frba.ddsi.donaciones.services.DonanteService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ActividadDonanteScheduler {
    private final DonanteService service;

    public ActividadDonanteScheduler(DonanteService service) {
        this.service = service;
    }

    /**
     * Revisión diaria de donantes inactivos. El horario y los días de inactividad se
     * configuran desde {@code ConfiguracionJobsConfig}.
     */
    @Transactional(rollbackFor = Exception.class)
    public void revisarActividadDonantes(int diasInactividad) {
        service.revisarActividades(diasInactividad);
    }
}
