package ar.edu.utn.frba.ddsi.notificaciones.services;

import ar.edu.utn.frba.ddsi.notificaciones.dto.notificaciones.SolicitudNotificacionDTO;
import ar.edu.utn.frba.ddsi.notificaciones.dto.alertas.AlertaWebhookDTO;
import ar.edu.utn.frba.ddsi.notificaciones.services.configuracion.ConfiguracionService;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Traduce las alertas de Alertmanager a notificaciones del dominio.
 *
 * <p>Reusa el pipeline existente: se persiste la notificación, se publica en Rabbit,
 * se envía por n8n y queda con reintentos y DLQ. La deduplicación la hace
 * {@link NotificadorService} por {@code idSolicitud}: una alerta disparada una vez
 * genera un solo aviso por destinatario, aunque Alertmanager repita el webhook.
 */
@Service
public class AlertaService {

    private static final Logger log = LoggerFactory.getLogger(AlertaService.class);

    private final NotificadorService notificadorService;
    private final ConfiguracionService configuracion;
    private final String emailsPorDefecto;

    public AlertaService(NotificadorService notificadorService,
                         ConfiguracionService configuracion,
                         @Value("${alertas.emails:}") String emails) {
        this.notificadorService = notificadorService;
        this.configuracion = configuracion;
        this.emailsPorDefecto = emails;
    }

    private List<String> destinatarios() {
        String emails = configuracion.obtener(ConfiguracionService.ALERTAS_EMAILS, emailsPorDefecto);
        return Arrays.stream(emails.split(","))
                .map(String::trim)
                .filter(email -> !email.isEmpty())
                .toList();
    }

    /** Devuelve cuantas notificaciones se encolaron (una por alerta y destinatario). */
    public int procesar(AlertaWebhookDTO webhook) {
        if (webhook == null || webhook.getAlerts() == null || webhook.getAlerts().isEmpty()) {
            return 0;
        }
        List<String> destinatarios = destinatarios();
        if (destinatarios.isEmpty()) {
            log.warn("[ALERTAS] Llego un webhook de Alertmanager pero alertas.emails esta vacio; "
                    + "no se encola nada.");
            return 0;
        }

        int encoladas = 0;
        for (AlertaWebhookDTO.Alerta alerta : webhook.getAlerts()) {
            for (String destinatario : destinatarios) {
                notificadorService.procesarSolicitudDeNotificacion(armarSolicitud(webhook, alerta, destinatario));
                encoladas++;
            }
        }
        log.info("[ALERTAS] {} notificaciones encoladas para {} alerta(s) y {} destinatario(s)",
                encoladas, webhook.getAlerts().size(), destinatarios.size());
        return encoladas;
    }

    private SolicitudNotificacionDTO armarSolicitud(AlertaWebhookDTO webhook,
                                                    AlertaWebhookDTO.Alerta alerta,
                                                    String destinatario) {
        String estado = alerta.getStatus() == null ? webhook.getStatus() : alerta.getStatus();
        String alertname = alerta.label("alertname");
        String servicio = alerta.label("application").equals("-")
                ? alerta.label("instance")
                : alerta.label("application");

        SolicitudNotificacionDTO dto = new SolicitudNotificacionDTO();
        dto.setIdSolicitud(idSolicitud(alerta, estado));
        dto.setMedioDeContacto("email");
        dto.setDireccionDeContacto(destinatario);
        dto.setAsuntoMensaje("[" + estado.toUpperCase() + "] " + alertname + " - " + servicio);
        dto.setCuerpoMensaje(cuerpo(webhook, alerta, estado));
        return dto;
    }

    /**
     * La clave incluye startsAt: un mismo fingerprint que vuelve a dispararse despues de
     * resolverse es un episodio nuevo y debe notificarse otra vez.
     */
    private String idSolicitud(AlertaWebhookDTO.Alerta alerta, String estado) {
        String inicio = alerta.getStartsAt() == null || alerta.getStartsAt().isBlank()
                ? "sin-inicio"
                : alerta.getStartsAt();
        String fingerprint = alerta.getFingerprint() == null || alerta.getFingerprint().isBlank()
                ? "sin-fingerprint"
                : alerta.getFingerprint();
        String clave = "alerta:" + fingerprint + ":" + estado + ":" + inicio;
        return clave.length() <= 255 ? clave : clave.substring(0, 255);
    }

    private String cuerpo(AlertaWebhookDTO webhook, AlertaWebhookDTO.Alerta alerta, String estado) {
        StringBuilder cuerpo = new StringBuilder()
                .append("Alerta: ").append(alerta.label("alertname")).append('\n')
                .append("Estado: ").append(estado).append('\n')
                .append("Severidad: ").append(alerta.label("severity")).append('\n')
                .append("Servicio: ").append(alerta.label("application")).append('\n')
                .append("Instancia: ").append(alerta.label("instance")).append('\n')
                .append("Resumen: ").append(alerta.annotation("summary")).append('\n')
                .append("Detalle: ").append(alerta.annotation("description")).append('\n')
                .append("Inicio: ").append(alerta.getStartsAt()).append('\n')
                .append("Fin: ").append(alerta.getEndsAt());

        if (webhook.getExternalURL() != null && !webhook.getExternalURL().isBlank()) {
            cuerpo.append('\n').append("Panel: ").append(webhook.getExternalURL());
        }
        return cuerpo.toString();
    }
}
