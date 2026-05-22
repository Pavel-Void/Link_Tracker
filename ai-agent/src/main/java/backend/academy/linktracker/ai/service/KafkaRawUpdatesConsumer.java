package backend.academy.linktracker.ai.service;

import backend.academy.linktracker.ai.dto.ProcessedLinkUpdate;
import backend.academy.linktracker.ai.dto.RawLinkUpdate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaRawUpdatesConsumer {

    private final RawUpdateProcessor processor;
    private final ProcessedUpdatesPublisher publisher;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${app.kafka.raw-topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "rawUpdatesKafkaListenerContainerFactory")
    public void consume(String payload) {
        RawLinkUpdate update;
        try {
            update = objectMapper.readValue(payload, RawLinkUpdate.class);
        } catch (JsonProcessingException e) {
            log.atError()
                    .addKeyValue("event", "raw_update_deserialization_error")
                    .addKeyValue("payload", payload)
                    .setCause(e)
                    .log("Ошибка десериализации сообщения");
            return;
        }
        if (update == null) {
            log.atWarn().addKeyValue("event", "raw_update_null").log("Получено пустое сообщение");
            return;
        }
        List<ProcessedLinkUpdate> processed = processor.process(update);
        if (processed.isEmpty()) {
            log.atInfo()
                    .addKeyValue("event", "raw_update_filtered")
                    .addKeyValue("updateId", update.id())
                    .log("Сообщение отфильтровано");
            return;
        }
        publisher.accept(processed);
    }
}
