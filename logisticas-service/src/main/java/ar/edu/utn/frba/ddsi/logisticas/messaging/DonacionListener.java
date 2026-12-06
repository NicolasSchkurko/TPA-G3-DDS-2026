package ar.edu.utn.frba.ddsi.logisticas.messaging;

import ar.edu.utn.frba.ddsi.logisticas.config.CorrelacionAmqp;
import ar.edu.utn.frba.ddsi.logisticas.dto.entrega.EntregaDTO;
import ar.edu.utn.frba.ddsi.logisticas.services.EntregaService;
import ar.edu.utn.frba.ddsi.logisticas.services.configuracion.ConfiguracionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
public class DonacionListener {

    private static final Logger log = LoggerFactory.getLogger(DonacionListener.class);

    private final EntregaService entregaService;
    private ConfiguracionService configuracion;
    private int intentosPorDefecto = 3;
    private long esperaMsPorDefecto = 2000;

    /** Constructor para tests que fijan los reintentos sin configuracion. */
    public DonacionListener(EntregaService entregaService, int intentos, long esperaMs) {
        this.entregaService = entregaService;
        this.intentosPorDefecto = intentos;
        this.esperaMsPorDefecto = esperaMs;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public DonacionListener(EntregaService entregaService, ConfiguracionService configuracion) {
        this(entregaService, 3, 2000);
        this.configuracion = configuracion;
    }

    @RabbitListener(queues = "#{colasDeEstaInstancia}")
    public void recibirDonacionParaEntregar(
            EntregaDTO peticion,
            @Header(name = CorrelacionAmqp.HEADER, required = false) String requestId) {
        CorrelacionAmqp.abrirContexto(requestId);
        try {
            this.procesarConReintentos(peticion);
        } finally {
            CorrelacionAmqp.cerrarContexto();
        }
    }

    private void procesarConReintentos(EntregaDTO peticion) {
        int intentos = configuracion != null
                ? configuracion.entero(ConfiguracionService.REINTENTOS, intentosPorDefecto)
                : intentosPorDefecto;
        long esperaMs = configuracion != null
                ? configuracion.entero(ConfiguracionService.ESPERA_REINTENTO_MS, (int) esperaMsPorDefecto)
                : esperaMsPorDefecto;
        RuntimeException ultimoFallo = null;

        for (int intento = 1; intento <= intentos; intento++) {
            try {
                entregaService.procesarPeticion(peticion);
                var resumen = peticion != null ? peticion.getDonacionResumen() : null;
                var ids = resumen != null ? resumen.getIdsDonaciones() : null;
                log.info("Donación recibida para logística donaciones={} ids={}",
                        ids != null ? ids.size() : 0, ids);
                return;
            } catch (IllegalArgumentException errorDeNegocio) {
                // Un payload inválido falla igual las veces que lo intentes: no se gasta más
                // intentos ni se frena la cola.
                log.warn("Donación descartada por datos inválidos: {}", errorDeNegocio.getMessage());
                return;
            } catch (DataIntegrityViolationException carrera) {
                // Carrera de duplicados o clave primaria: otra instancia ya la registró con éxito
                log.info("Donación ya registrada por otra instancia concurrente: {}", carrera.getMessage());
                return;
            } catch (RuntimeException error) {
                ultimoFallo = error;
                log.warn("Falló el procesamiento de una donación (intento {} de {}): {}",
                        intento, intentos, error.getMessage());
                if (intento < intentos && !dormir(esperaMs)) {
                    // Si el contexto se está cerrando, el hilo se interrumpe durante la espera:
                    // no tiene sentido seguir reintentando contra un servicio que se apaga.
                    throw new AmqpRejectAndDontRequeueException(
                            "Listener interrumpido durante la espera entre reintentos", ultimoFallo);
                }
            }
        }

        // Rechazo sin requeue explícito: es lo que manda el mensaje a la DLQ.
        log.error("La donación no se pudo procesar en {} intentos, va a la cola de mensajes "
                + "muertos", intentos, ultimoFallo);
        throw new AmqpRejectAndDontRequeueException(
                "Donación no procesable tras " + intentos + " intentos", ultimoFallo);
    }

    private boolean dormir(long esperaMs) {
        try {
            Thread.sleep(esperaMs);
            return true;
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
            log.debug("Se interrumpió la espera entre reintentos");
            return false;
        }
    }
}