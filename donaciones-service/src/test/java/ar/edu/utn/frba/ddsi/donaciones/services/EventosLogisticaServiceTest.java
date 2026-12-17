package ar.edu.utn.frba.ddsi.donaciones.services;

import ar.edu.utn.frba.ddsi.donaciones.dto.incentivos.IncentivosDonacionDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.EventoLogisticaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.CategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.bienes.SubcategoriaBien;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donador.Donante;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.personas.juridica.Juridica;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorEventosLogistica;
import ar.edu.utn.frba.ddsi.donaciones.models.gestores.GestorIncentivos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("EventosLogisticaService")
class EventosLogisticaServiceTest {

    private final GestorEventosLogistica gestorEventos = mock(GestorEventosLogistica.class);
    private final GestorIncentivos gestorIncentivos = mock(GestorIncentivos.class);
    private final EventosLogisticaService servicio = new EventosLogisticaService(gestorEventos, gestorIncentivos);

    @AfterEach
    void limpiarTransaccion() {
        // clear() también apaga actualTransactionActive; clearSynchronization() lo dejaba prendido
        // y contaminaba tests posteriores que consultan isActualTransactionActive().
        TransactionSynchronizationManager.clear();
    }

    private static EventoLogisticaDTO evento() {
        EventoLogisticaDTO evento = new EventoLogisticaDTO();
        evento.setId(1L);
        evento.setTipoEvento("ENTREGA_CONFIRMADA");
        return evento;
    }

    private static Donacion donacionConDonante(UUID donanteId) {
        Donacion donacion = new Donacion();
        donacion.setId(UUID.randomUUID());
        donacion.setBienes(new java.util.ArrayList<>());
        Donante donante = new Donante();
        donante.setId(donanteId);
        donacion.setDonante(donante);

        SubcategoriaBien subcategoria = mock(SubcategoriaBien.class);
        CategoriaBien categoria = mock(CategoriaBien.class);
        when(subcategoria.getNombre()).thenReturn("Almacenes");
        when(subcategoria.getCategoria()).thenReturn(categoria);
        when(categoria.getNombre()).thenReturn("Alimentos");
        donacion.setSubcategoria(subcategoria);

        EntidadBeneficiaria entidad = mock(EntidadBeneficiaria.class);
        Juridica juridica = mock(Juridica.class);
        when(entidad.getPersonaJuridica()).thenReturn(juridica);
        when(juridica.getRazonSocial()).thenReturn("Fundación Test");
        donacion.setEntidad(entidad);
        return donacion;
    }

    @Test
    @DisplayName("Si el evento no confirmó una entrega no toca la outbox de incentivos")
    void eventoNoEntregadoNoEncolaIncentivos() {
        when(gestorEventos.procesarEvento(any(), any())).thenReturn(Optional.empty());

        servicio.procesarEvento(evento(), List.of());

        verifyNoInteractions(gestorIncentivos);
    }

    @Test
    @DisplayName("ENTREGA_CONFIRMADA encola el impacto del donante e intenta enviarlo")
    void entregaConfirmadaEncolaEIntentaAhora() {
        Donacion donacion = donacionConDonante(UUID.randomUUID());
        UUID outboxId = UUID.randomUUID();
        when(gestorEventos.procesarEvento(any(), any())).thenReturn(Optional.of(donacion));
        when(gestorIncentivos.encolarImpacto(eq(donacion.getDonante().getId()), any()))
                .thenReturn(outboxId);

        servicio.procesarEvento(evento(), List.of());

        verify(gestorIncentivos).encolarImpacto(eq(donacion.getDonante().getId()),
                any(IncentivosDonacionDTO.class));
        verify(gestorIncentivos).intentarAhora(outboxId);
    }

    @Test
    @DisplayName("En transacción, el intento inmediato espera al commit")
    void intentoInmediatoEsperaAlCommit() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        Donacion donacion = donacionConDonante(UUID.randomUUID());
        UUID outboxId = UUID.randomUUID();
        when(gestorEventos.procesarEvento(any(), any())).thenReturn(Optional.of(donacion));
        when(gestorIncentivos.encolarImpacto(eq(donacion.getDonante().getId()), any()))
                .thenReturn(outboxId);

        servicio.procesarEvento(evento(), List.of());

        verify(gestorIncentivos).encolarImpacto(eq(donacion.getDonante().getId()),
                any(IncentivosDonacionDTO.class));
        verify(gestorIncentivos, never()).intentarAhora(any());

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }

        verify(gestorIncentivos, times(1)).intentarAhora(outboxId);
    }

    @Test
    @DisplayName("Si la donación no tiene donante no se encola nada")
    void donacionSinDonanteNoEncola() {
        Donacion donacion = donacionConDonante(null);
        when(gestorEventos.procesarEvento(any(), any())).thenReturn(Optional.of(donacion));

        servicio.procesarEvento(evento(), List.of());

        verifyNoInteractions(gestorIncentivos);
    }

    @Test
    @DisplayName("Una falla al encolar se propaga para revertir la transacción")
    void fallaAlEncolarSePropaga() {
        Donacion donacion = donacionConDonante(UUID.randomUUID());
        when(gestorEventos.procesarEvento(any(), any())).thenReturn(Optional.of(donacion));
        when(gestorIncentivos.encolarImpacto(any(), any()))
                .thenThrow(new IllegalStateException("no se pudo serializar"));

        assertThrows(IllegalStateException.class,
                () -> servicio.procesarEvento(evento(), List.of()));
    }

    @Test
    @DisplayName("El procesamiento del evento es transaccional en el servicio")
    void procesarEventoEsTransaccional() throws NoSuchMethodException {
        Method method = EventosLogisticaService.class.getMethod(
                "procesarEvento", EventoLogisticaDTO.class, List.class);
        assertTrue(method.isAnnotationPresent(Transactional.class));
    }
}
