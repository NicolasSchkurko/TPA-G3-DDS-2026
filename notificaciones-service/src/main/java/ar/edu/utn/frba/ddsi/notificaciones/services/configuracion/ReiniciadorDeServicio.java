package ar.edu.utn.frba.ddsi.notificaciones.services.configuracion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reinicio administrado desde el panel: sale de forma asincronica (exit 0) para que Docker
 * levante el contenedor de nuevo con la politica {@code restart: unless-stopped}.
 */
@Component
public class ReiniciadorDeServicio {

    private static final Logger log = LoggerFactory.getLogger(ReiniciadorDeServicio.class);

    public void reiniciar() {
        Thread hilo = new Thread(() -> {
            try {
                // Deja que la respuesta 202 llegue al front antes de cerrar.
                Thread.sleep(700);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            log.warn("Reinicio solicitado desde el panel de administracion; saliendo");
            System.exit(0);
        }, "reinicio-desde-panel");
        hilo.setDaemon(false);
        hilo.start();
    }
}
