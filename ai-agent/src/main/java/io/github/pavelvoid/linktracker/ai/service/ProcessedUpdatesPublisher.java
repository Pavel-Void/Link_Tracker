package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.properties.AiAgentKafkaProperties;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProcessedUpdatesPublisher {

    private final KafkaTemplate<String, ProcessedLinkUpdate> kafkaTemplate;
    private final AiAgentKafkaProperties kafkaProperties;

    public void accept(List<ProcessedLinkUpdate> updates) {
        for (ProcessedLinkUpdate update : updates) {
            if (update == null) {
                continue;
            }
            String key = update.id() == null ? "unknown" : update.id().toString();
            kafkaTemplate.send(kafkaProperties.getProcessedTopic(), key, update).join();
            log.atInfo()
                    .addKeyValue("event", "processed_update_sent")
                    .addKeyValue("updateId", update.id())
                    .log("Сообщение обработано и отправлено");
        }
    }
}
