package ar.edu.utn.frba.ddsi.front.services;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Difunde invalidaciones a los navegadores conectados; los datos se vuelven a leer
 * mediante las APIs autenticadas y acotadas a la entidad de cada sesión. */
@Component
public class FrontLiveUpdates {

    private final CopyOnWriteArrayList<SseEmitter> clients = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        clients.add(emitter);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> clients.remove(emitter));
        emitter.onError(error -> clients.remove(emitter));
        send(emitter, "conectado", Map.of("ok", true));
        return emitter;
    }

    public void publish(String tipo) {
        Map<String, String> data = Map.of("tipo", tipo == null ? "cambio" : tipo);
        clients.forEach(client -> send(client, "actualizacion", data));
    }

    @Scheduled(fixedRate = 20000)
    public void heartbeat() {
        clients.forEach(client -> send(client, "heartbeat", Map.of("ok", true)));
    }

    private void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException | IllegalStateException error) {
            clients.remove(emitter);
            emitter.completeWithError(error);
        }
    }
}
