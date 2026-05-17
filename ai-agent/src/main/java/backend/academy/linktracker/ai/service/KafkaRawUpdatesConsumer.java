package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.dto.RawLinkUpdate;
import backend.academy.linktracker.ai.properties.AiAgentKafkaProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaRawUpdatesConsumer {

    private final RawUpdateProcessor processor;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final AiAgentKafkaProperties kafkaProperties;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.raw-topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "rawUpdatesKafkaListenerContainerFactory")
    public void consume(String payload) throws JsonProcessingException {
        RawLinkUpdate update = objectMapper.readValue(payload, RawLinkUpdate.class);
        if (update == null) {
            log.atWarn().addKeyValue("event", "raw_update_null").log("Получено пустое сообщение");
            return;
        }
        ProcessedLinkUpdate processed = processor.process(update);
        if (processed == null) {
            log.atInfo()
                    .addKeyValue("event", "raw_update_filtered")
                    .addKeyValue("updateId", update.id())
                    .log("Сообщение отфильтровано");
            return;
        }
        String key = processed.id() == null ? "unknown" : processed.id().toString();
        String outPayload = objectMapper.writeValueAsString(processed);
        kafkaTemplate.send(kafkaProperties.getProcessedTopic(), key, outPayload);
        log.atInfo()
                .addKeyValue("event", "raw_update_processed")
                .addKeyValue("updateId", processed.id())
                .log("Сообщение обработано и отправлено");
    }
}
