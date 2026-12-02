package ar.edu.utn.frba.ddsi.notificaciones.controllers;

import ar.edu.utn.frba.ddsi.notificaciones.dto.alertas.AlertaWebhookDTO;
import ar.edu.utn.frba.ddsi.notificaciones.services.AlertaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receptor de alertas de Alertmanager. Queda detras del filtro de IP interna y no se
 * publica fuera de la red Docker.
 */
@RestController
@RequestMapping("/api/notificaciones/alerta")
@Tag(name = "Alertas del sistema", description = "Webhook interno para convertir alertas de observabilidad en notificaciones.")
public class AlertaController {

    private static final Logger log = LoggerFactory.getLogger(AlertaController.class);

    private final AlertaService alertaService;

    public AlertaController(AlertaService alertaService) {
        this.alertaService = alertaService;
    }

    @Operation(summary = "Recibir alertas de Alertmanager y encolarlas como notificaciones")
    @PostMapping
    public ResponseEntity<Void> recibir(@RequestBody AlertaWebhookDTO webhook) {
        log.info("[HTTP] POST /api/notificaciones/alerta | estado='{}', alertas={}",
                webhook != null ? webhook.getStatus() : null,
                webhook != null && webhook.getAlerts() != null ? webhook.getAlerts().size() : 0);
        alertaService.procesar(webhook);
        return ResponseEntity.accepted().build();
    }
}
