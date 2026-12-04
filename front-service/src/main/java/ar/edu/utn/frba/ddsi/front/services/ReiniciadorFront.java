package ar.edu.utn.frba.ddsi.front.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Reinicio del propio front desde el panel: sale de forma asincronica (exit 0) para que Docker
 * lo levante de nuevo con la politica {@code restart: unless-stopped}. Las sesiones viven en
 * memoria, asi que al volver todos tienen que loguearse otra vez.
 */
@Component
public class ReiniciadorFront {

    private static final Logger log = LoggerFactory.getLogger(ReiniciadorFront.class);

    public void reiniciar() {
        Thread hilo = new Thread(() -> {
            try {
                // Deja que la respuesta del panel llegue al navegador antes de cerrar.
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            log.warn("Reinicio del front solicitado desde el panel; saliendo");
            System.exit(0);
        }, "reinicio-front-desde-panel");
        hilo.setDaemon(false);
        hilo.start();
    }
}
