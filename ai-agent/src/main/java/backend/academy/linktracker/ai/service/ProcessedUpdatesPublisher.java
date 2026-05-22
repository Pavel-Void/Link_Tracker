package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.properties.AiAgentKafkaProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProcessedUpdatesPublisher {

    private final GroupingService groupingService;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final AiAgentKafkaProperties kafkaProperties;
    private final ObjectMapper objectMapper;

    public void accept(List<ProcessedLinkUpdate> updates) {
        List<ProcessedLinkUpdate> ready = groupingService.add(updates);
        sendAll(ready);
    }

    @Scheduled(fixedDelay = 1000)
    public void flushExpired() {
        List<ProcessedLinkUpdate> ready = groupingService.flushExpired();
        sendAll(ready);
    }

    private void sendAll(List<ProcessedLinkUpdate> updates) {
        if (updates == null || updates.isEmpty()) {
            return;
        }
        for (ProcessedLinkUpdate update : updates) {
            if (update == null) {
                continue;
            }
            String key = update.id() == null ? "unknown" : update.id().toString();
            try {
                String payload = objectMapper.writeValueAsString(update);
                kafkaTemplate.send(kafkaProperties.getProcessedTopic(), key, payload);
                log.atInfo()
                        .addKeyValue("event", "processed_update_sent")
                        .addKeyValue("updateId", update.id())
                        .log("Сообщение обработано и отправлено");
            } catch (JsonProcessingException e) {
                log.atError()
                        .addKeyValue("event", "processed_update_serialization_error")
                        .addKeyValue("updateId", update.id())
                        .setCause(e)
                        .log("Ошибка сериализации обработанного сообщения");
            }
        }
    }
}
