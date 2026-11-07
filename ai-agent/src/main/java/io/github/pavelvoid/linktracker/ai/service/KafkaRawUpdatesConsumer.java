package io.github.pavelvoid.linktracker.ai.service;

import io.github.pavelvoid.linktracker.ai.dto.ProcessedLinkUpdate;
import io.github.pavelvoid.linktracker.ai.dto.RawLinkUpdate;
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

    @KafkaListener(
            topics = "${app.kafka.raw-topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "rawUpdatesKafkaListenerContainerFactory")
    public void consume(RawLinkUpdate update) {
        log.atInfo().addKeyValue("event", "raw_update_received").log("Получено сырое обновление из Kafka");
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
