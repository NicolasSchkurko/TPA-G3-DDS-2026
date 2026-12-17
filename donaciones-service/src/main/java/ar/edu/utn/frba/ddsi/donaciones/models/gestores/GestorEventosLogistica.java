package ar.edu.utn.frba.ddsi.donaciones.models.gestores;

import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.EventoLogisticaDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadEntregaDTO;
import ar.edu.utn.frba.ddsi.donaciones.dto.logistica.PayloadInicioRutaDTO;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.ContactosDeDonacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionEntregaFallidaDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.datos.NotificacionViajeDatos;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Donacion;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.donaciones.Estado;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.mediodecontacto.MedioDeContacto;
import ar.edu.utn.frba.ddsi.donaciones.models.entities.notificaciones.FabricaEstrategiasNotificacion;
import ar.edu.utn.frba.ddsi.donaciones.exceptions.EventoYaProcesadoException;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeDonaciones;
import ar.edu.utn.frba.ddsi.donaciones.models.repositories.interfaces.RepositorioDeEventosProcesados;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GestorEventosLogistica {
  private static final Logger log = LoggerFactory.getLogger(GestorEventosLogistica.class);

  private final RepositorioDeDonaciones repositorioDonaciones;
  private final FabricaEstrategiasNotificacion fabricaEstrategias;
  private final RepositorioDeEventosProcesados repoEventosProcesados;
  private final ObjectMapper objectMapper;

  public GestorEventosLogistica(RepositorioDeDonaciones repositorioDonaciones,
                                FabricaEstrategiasNotificacion fabricaEstrategias,
                                RepositorioDeEventosProcesados repoEventosProcesados,
                                ObjectMapper objectMapper) {
    this.repositorioDonaciones = repositorioDonaciones;
    this.fabricaEstrategias = fabricaEstrategias;
    this.repoEventosProcesados = repoEventosProcesados;
    this.objectMapper = objectMapper;
  }

  /** Aplica el evento de logística. Devuelve la donación si el evento confirmó su entrega y quedó
   * ENTREGADO; vacío en cualquier otro caso (incluido un duplicado ignorado). */
  @Transactional(rollbackFor = Exception.class)
  public Optional<Donacion> procesarEvento(EventoLogisticaDTO evento, List<MedioDeContacto> contactosAdministradores) {
    reclamarEvento(evento.getId());

    return switch (evento.getTipoEvento()) {
      case "INICIO_RUTA" -> {
        manejarInicioRuta(evento);
        yield Optional.empty();
      }
      // Logística publica RECEPCION_CONFIRMADA cuando la entidad confirma la recepción
      // (PublicadorEventosLogistica). El contrato quedó desalineado y el evento se ignoraba
      // como "desconocido": la donación nunca pasaba a ENTREGADO.
      case "ENTREGA_CONFIRMADA", "RECEPCION_CONFIRMADA" -> manejarEntregaConfirmada(evento);
      case "ENTREGA_FALLIDA" -> {
        manejarEntregaFallida(evento, contactosAdministradores);
        yield Optional.empty();
      }
      case "REINGRESO_DEPOSITO" -> {
        manejarReingresoDeposito(evento);
        yield Optional.empty();
      }
      default -> {
        log.warn("Evento de logística desconocido: {}", evento.getTipoEvento());
        yield Optional.empty();
      }
    };
  }

  /** Inserta la fila de deduplicación al comienzo de esta transacción. */
  private void reclamarEvento(Long idEvento) {
    try {
      repoEventosProcesados.reclamar(idEvento);
    } catch (DataIntegrityViolationException carrera) {
      throw new EventoYaProcesadoException(idEvento, carrera);
    }
  }

  private void manejarInicioRuta(EventoLogisticaDTO evento) {
    if (evento.getPayloadJson() == null || evento.getPayloadJson().isEmpty()) {
      log.warn("Evento INICIO_RUTA {} sin payload, se ignora.", evento.getId());
      return;
    }

    PayloadInicioRutaDTO payload;
    try {
      payload = objectMapper.readValue(evento.getPayloadJson(), PayloadInicioRutaDTO.class);
    } catch (Exception e) {
      log.warn("Error parseando payload de la ruta {}: {}", evento.getId(), e.getMessage());
      return;
    }

    if (payload.getItems() == null) {
      return;
    }

    // Try/catch DENTRO del loop: antes envolvía todo el for, así que un solo item con un UUID
    // malformado o una donación sin entidad/donante asignado (NPE al armar la notificación)
    // abortaba el procesamiento del resto de los items de ESTE evento INICIO_RUTA.
    for (String idTexto : payload.getItems()) {
      try {
        UUID idDonacion = UUID.fromString(idTexto);
        repositorioDonaciones.obtenerPorId(idDonacion).ifPresent(donacion -> {
          if (!puedeIniciarRuta(donacion.getEstado())) {
            log.warn("Ignorando INICIO_RUTA {} para la donación {}: estado actual {} ya no admite el traslado.",
                evento.getId(), idDonacion, donacion.getEstado());
            return;
          }
          donacion.actualizarEstado(Estado.EN_TRASLADO, "Ruta iniciada por Logística");
          repositorioDonaciones.guardar(donacion);
          fabricaEstrategias.ejecutar(new NotificacionViajeDatos(
              payload.getUrlRuta(),
              ContactosDeDonacion.donante(donacion),
              ContactosDeDonacion.entidad(donacion)
          ));
        });
      } catch (Exception e) {
        log.error("Error procesando item '{}' de la ruta {}: {}", idTexto, evento.getId(), e.getMessage());
      }
    }
  }

  /** Un INICIO_RUTA sólo puede mover una donación que todavía no llegó a un estado terminal. */
  private static boolean puedeIniciarRuta(Estado estado) {
    return estado == Estado.EN_DEPOSITO
        || estado == Estado.PENDIENTE_ASIGNACION
        || estado == Estado.ASIGNADO
        || estado == Estado.LISTA_PARA_ENTREGAR;
  }

  private Optional<Donacion> manejarEntregaConfirmada(EventoLogisticaDTO evento) {
    UUID idDonacion = UUID.fromString(evento.getReferenciaId());
    Optional<Donacion> donacionOpt = repositorioDonaciones.obtenerPorId(idDonacion);
    if (donacionOpt.isEmpty()) {
      return Optional.empty();
    }

    Donacion donacion = donacionOpt.get();
    if (donacion.getEstado() == Estado.ENTREGADO) {
      log.info("Ignorando ENTREGA_CONFIRMADA {} duplicada para la donación {}: ya está ENTREGADO.",
          evento.getId(), idDonacion);
      return Optional.empty();
    }
    donacion.actualizarEstado(Estado.ENTREGADO, "Entrega confirmada por la entidad");
    repositorioDonaciones.guardar(donacion);
    log.info("Recepción confirmada donacion={} entidad={} donante={}",
        idDonacion,
        donacion.getEntidad() != null ? donacion.getEntidad().getId() : null,
        donacion.getDonante() != null ? donacion.getDonante().getId() : null);
    if (donacion.getNecesidad() != null && !donacion.getNecesidad().isActiva()) {
      log.info("Necesidad cerrada por objetivo cumplido necesidad={} donacion={}",
          donacion.getNecesidad().getId(), idDonacion);
    }

    PayloadEntregaDTO payload = parsearPayloadEntrega(evento);

    try {
      fabricaEstrategias.ejecutar(new NotificacionEntregaDatos(
              payload,
              ContactosDeDonacion.donante(donacion),
              ContactosDeDonacion.entidad(donacion)
      ));
    } catch (Exception e) {
      log.warn("No se pudo enviar la notificación de entrega para la donación {}: {}", idDonacion, e.getMessage());
    }
    return Optional.of(donacion);
  }

  private void manejarEntregaFallida(EventoLogisticaDTO evento, List<MedioDeContacto> contactosAdministradores) {
    UUID idDonacion = UUID.fromString(evento.getReferenciaId());
    repositorioDonaciones.obtenerPorId(idDonacion).ifPresent(donacion -> {
      Estado actual = donacion.getEstado();
      if (actual == Estado.ENTREGADO || actual == Estado.ENTREGA_FALLIDA || actual == Estado.EN_DEPOSITO) {
        log.warn("Ignorando ENTREGA_FALLIDA {} para la donación {}: estado actual {}.",
            evento.getId(), idDonacion, actual);
        return;
      }
      String justificacion = evento.getJustificacion() != null ? evento.getJustificacion() : "Falla reportada en destino";
      donacion.actualizarEstado(Estado.ENTREGA_FALLIDA, justificacion);
      repositorioDonaciones.guardar(donacion);
      log.info("Entrega fallida donacion={} motivo={}", idDonacion, justificacion);

      PayloadEntregaDTO payload = parsearPayloadEntrega(evento);
      try {
        fabricaEstrategias.ejecutar(new NotificacionEntregaFallidaDatos(
                payload,
                ContactosDeDonacion.donante(donacion),
                ContactosDeDonacion.entidad(donacion),
                contactosAdministradores
        ));
      } catch (Exception e) {
        log.warn("No se pudo enviar la notificación de entrega fallida para la donación {}: {}", idDonacion, e.getMessage());
      }
    });
  }

  private void manejarReingresoDeposito(EventoLogisticaDTO evento) {
    UUID idDonacion = UUID.fromString(evento.getReferenciaId());
    Optional<Donacion> donacionOpt = repositorioDonaciones.obtenerPorId(idDonacion);

    if (donacionOpt.isPresent()) {
      Donacion donacion = donacionOpt.get();
      Estado actual = donacion.getEstado();
      if (actual == Estado.ENTREGADO || actual == Estado.VENCIDO || actual == Estado.EN_DEPOSITO) {
        log.warn("Ignorando REINGRESO_DEPOSITO {} para la donación {}: estado actual {}.",
            evento.getId(), idDonacion, actual);
        return;
      }
      donacion.actualizarEstado(Estado.EN_DEPOSITO, "Reingresado a depósito tras revisión de entrega fallida");
      repositorioDonaciones.guardar(donacion);
      log.info("Reingreso a depósito donacion={} estadoAnterior={}", idDonacion, actual);
    }
  }

  private PayloadEntregaDTO parsearPayloadEntrega(EventoLogisticaDTO evento) {
    try {
      return objectMapper.readValue(evento.getPayloadJson(), PayloadEntregaDTO.class);
    } catch (Exception e) {
      log.warn("Error parseando datos de entrega del evento {}: {}", evento.getId(), e.getMessage());
      return new PayloadEntregaDTO();
    }
  }
}
