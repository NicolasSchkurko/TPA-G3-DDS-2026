package ar.edu.utn.frba.ddsi.donaciones.services;

import ar.edu.utn.frba.ddsi.donaciones.dto.incentivos.IncentivosDonacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.EventoLogisticaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorEventosLogistica;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorIncentivos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.UUID;

/**
 * Orquesta el procesamiento de un evento de logística: el gestor aplica el cambio de estado y,
 * si la entrega quedó confirmada, se encola el impacto en incentivos dentro de la misma
 * transacción. Así {@link GestorEventosLogistica} no depende de otro gestor.
 */
@Service
public class EventosLogisticaService {

    private final GestorEventosLogistica gestorEventosLogistica;
    private final GestorIncentivos gestorIncentivos;

    public EventosLogisticaService(GestorEventosLogistica gestorEventosLogistica,
                                   GestorIncentivos gestorIncentivos) {
        this.gestorEventosLogistica = gestorEventosLogistica;
        this.gestorIncentivos = gestorIncentivos;
    }

    @Transactional(rollbackFor = Exception.class)
    public void procesarEvento(EventoLogisticaDTO evento, List<MedioDeContacto> contactosAdministradores) {
        gestorEventosLogistica.procesarEvento(evento, contactosAdministradores)
                .ifPresent(this::encolarImpactoEnIncentivos);
    }

    private void encolarImpactoEnIncentivos(Donacion donacion) {
        UUID donanteId = donacion.getDonante() != null ? donacion.getDonante().getId() : null;
        if (donanteId == null) {
            return;
        }
        IncentivosDonacionDTO dto = IncentivosDonacionDTO.desde(donacion);
        UUID outboxId = gestorIncentivos.encolarImpacto(donanteId, dto);
        Runnable notificarIncentivos = () -> gestorIncentivos.intentarAhora(outboxId);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notificarIncentivos.run();
                }
            });
        } else {
            notificarIncentivos.run();
        }
    }
}
