package ar.edu.utn.frba.ddsi.front.messaging;

import ar.edu.utn.frba.ddsi.front.config.LiveLogisticaRabbitConfig;
import ar.edu.utn.frba.ddsi.front.services.FrontLiveUpdates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class LiveLogisticaListener {

    private final ObjectMapper objectMapper;
    private final FrontLiveUpdates liveUpdates;

    public LiveLogisticaListener(ObjectMapper objectMapper, FrontLiveUpdates liveUpdates) {
        this.objectMapper = objectMapper;
        this.liveUpdates = liveUpdates;
    }

    @RabbitListener(queues = LiveLogisticaRabbitConfig.QUEUE)
    public void onLogisticaEvent(Message message) {
        try {
            JsonNode event = objectMapper.readTree(message.getBody());
            String type = event.path("tipoEvento").asText("entrega");
            liveUpdates.publish(type);
        } catch (Exception error) {
            throw new IllegalArgumentException("No se pudo interpretar un evento de logística", error);
        }
    }
}
