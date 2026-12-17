package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.EntidadPropia;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.PropuestaAsignacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.asignadordonaciones.ResultadoMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.entidadbeneficiaria.EntidadBeneficiaria;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.necesidades.Necesidad;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.FabricaEstrategiasNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.TipoEventoNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionDonacionAsignadaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MediosDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeResultadosMatchmaking;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeNecesidades;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

@Service
public class GestorAsignaciones {

    private static final Logger log = LoggerFactory.getLogger(GestorAsignaciones.class);
    private RepositorioDeDonaciones repositorioDonaciones;
    private RepositorioDeNecesidades repositorioNecesidades;
    private FabricaEstrategiasNotificacion fabricaEstrategiasNotificacion;
    private final Map<Estado, Counter> transiciones;

    public GestorAsignaciones(RepositorioDeDonaciones repositorioDonaciones,
                              RepositorioDeNecesidades repositorioNecesidades,
                              FabricaEstrategiasNotificacion fabricaEstrategiasNotificacion,
                              MeterRegistry meterRegistry) {
        this.repositorioDonaciones = repositorioDonaciones;
        this.repositorioNecesidades = repositorioNecesidades;
        this.fabricaEstrategiasNotificacion = fabricaEstrategiasNotificacion;
        this.transiciones = new EnumMap<>(Estado.class);
        for (Estado estado : Estado.values()) {
            transiciones.put(estado, Counter.builder("tpa.donaciones.transiciones")
                    .description("Cambios de estado de donaciones")
                    .tag("estado", estado.name())
                    .register(meterRegistry));
        }
    }

    public void asignarPropuesta(Donacion donacion, PropuestaAsignacion  propuesta) {
        if (donacion != null && propuesta != null && propuesta.getEntidad() != null
                && EntidadPropia.esPropia(donacion.getDonante(), propuesta.getEntidad())) {
            throw new IllegalArgumentException(
                    "No se puede asignar la donación a la entidad beneficiaria propia del donante (mismo usuario).");
        }
        asignarEntidad(donacion.getId(), propuesta.getEntidad());
        agregarDonacionANecesidad(propuesta.getNecesidad().getId(), donacion);
    }

    public Donacion cambiarEstado(UUID id, String nuevoEstado, String justificacion) {
        Donacion donacion = repositorioDonaciones.obtenerPorId(id)
                .orElseThrow(() -> new EntityNotFoundException("Donación no encontrada con ID: " + id));

        Estado estado = parseEstado(nuevoEstado);
        validarCambioManualDeEstado(donacion, estado);
        Estado anterior = donacion.getEstado();

        donacion.actualizarEstado(estado, justificacion);
        log.info("Cambio de estado donacion={} de={} a={} motivo={}",
                donacion.getId(), anterior, estado, justificacion);

        // Las acciones posteriores van ANTES de guardar: si fallan (por ejemplo porque la donación todavía no tiene
        // entidad asignada), el estado nuevo no debe quedar persistido.
        procesarAccionesPostCambioEstado(donacion, estado, nuevoEstado);

        repositorioDonaciones.guardar(donacion);
        transiciones.get(estado).increment();
        return donacion;
    }

    private void validarCambioManualDeEstado(Donacion donacion, Estado nuevoEstado) {
        Estado estadoActual = donacion.getEstado();
        if (esEstadoControladoPorLogistica(estadoActual)) {
            throw new IllegalArgumentException(
                    "La donación está en un estado controlado por logística. Para modificarla, "
                            + "continuá el flujo con la entidad y el chofer; si la entrega fue "
                            + "rechazada, usá la acción de reingreso a depósito.");
        }
        if (esEstadoControladoPorLogistica(nuevoEstado)) {
            throw new IllegalArgumentException(
                    "Los estados de traslado y entrega se actualizan automáticamente desde el "
                            + "flujo logístico.");
        }
    }

    private boolean esEstadoControladoPorLogistica(Estado estado) {
        return estado == Estado.EN_TRASLADO
                || estado == Estado.ENTREGADO
                || estado == Estado.ENTREGA_FALLIDA;
    }

    private Estado parseEstado(String nuevoEstado) {
        if (nuevoEstado == null) {
            throw new IllegalArgumentException("El nuevo estado no puede ser nulo");
        }

        switch (nuevoEstado.trim().toUpperCase()) {
            case "PENDIENTE_INGRESO":
                return Estado.PENDIENTE_INGRESO;
            case "EN_DEPOSITO":
                return Estado.EN_DEPOSITO;
            case "PENDIENTE_ASIGNACION":
                return Estado.PENDIENTE_ASIGNACION;
            case "ASIGNADO":
                return Estado.ASIGNADO;
            case "LISTA_PARA_ENTREGAR":
                return Estado.LISTA_PARA_ENTREGAR;
            case "EN_TRASLADO":
                return Estado.EN_TRASLADO;
            case "ENTREGADO":
                return Estado.ENTREGADO;
            case "ENTREGA_FALLIDA":
                return Estado.ENTREGA_FALLIDA;
            case "VENCIDO":
                return Estado.VENCIDO;
            default:
                throw new IllegalArgumentException("Estado desconocido: " + nuevoEstado);
        }
    }

    private void procesarAccionesPostCambioEstado(Donacion donacion, Estado estado, String nuevoEstado) {
        boolean esAsignado = "ASIGNADO".equalsIgnoreCase(nuevoEstado) || estado == Estado.ASIGNADO;
        if (!esAsignado) {
            return;
        }

        if (donacion.getEntidad() == null) {
            throw new IllegalArgumentException(
                    "No se puede marcar la donación " + donacion.getId() + " como ASIGNADO: todavía no tiene una entidad beneficiaria asignada.");
        }
        if (donacion.getSubcategoria() == null) {
            throw new IllegalArgumentException(
                    "No se puede marcar la donación " + donacion.getId() + " como ASIGNADO: no tiene subcategoría.");
        }

        // A incentivos se le reporta recién al ENTREGAR (GestorEventosLogistica), no al asignar:
        // sus reglas de misión cuentan donaciones "ENTREGADA", y una asignación todavía no lo es.
        fabricaEstrategiasNotificacion.ejecutar(
                TipoEventoNotificacion.DONACION_ASIGNADA,
                datosNotificacionAsignada(donacion));
    }

    private NotificacionDonacionAsignadaDatos datosNotificacionAsignada(Donacion donacion) {
        MediosDeContacto contactoDonante = donacion.getDonante() != null && donacion.getDonante().getPersona() != null
                ? donacion.getDonante().getPersona().getMediosDeContacto()
                : null;
        MediosDeContacto contactoEntidad =
                donacion.getEntidad() != null && donacion.getEntidad().getPersonaJuridica() != null
                        ? donacion.getEntidad().getPersonaJuridica().getMediosDeContacto()
                        : null;
        return new NotificacionDonacionAsignadaDatos(donacion, contactoDonante, contactoEntidad);
    }

    private void asignarEntidad(UUID donacionId, EntidadBeneficiaria entidad) {
        java.util.Optional<Donacion> donacionOpt = repositorioDonaciones.obtenerPorId(donacionId);
        Donacion donacion = donacionOpt == null ? null : donacionOpt.orElse(null);
        if (donacion != null && EntidadPropia.esPropia(donacion.getDonante(), entidad)) {
            throw new IllegalArgumentException(
                    "No se puede asignar la donación a la entidad beneficiaria propia del donante (mismo usuario).");
        }
        try {
            repositorioDonaciones.asignarEntidad(donacionId, entidad);
            log.info("Entidad asignada a la donación {}", donacionId);
        } catch (IllegalArgumentException e) {
            log.warn("Error al asignar entidad: {}", e.getMessage());
        }
    }

    private void agregarDonacionANecesidad(UUID necesidadId, Donacion donacion) {
        try {
            Necesidad necesidad = repositorioNecesidades.findById(necesidadId)
                .orElseThrow(() -> new IllegalArgumentException(
                    "No se encontró la Necesidad con ID: " + necesidadId));
            necesidad.registrarDonacionAsignada(donacion);
            repositorioDonaciones.guardar(donacion);
            log.info("Donación registrada en la necesidad {}", necesidadId);
        } catch (IllegalArgumentException e) {
            log.warn("Error al registrar donación en necesidad: {}", e.getMessage());
        }
    }

}
