package backend.academy.linktracker.bot.service;

import backend.academy.linktracker.bot.dto.LinkUpdate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "kafka", matchIfMissing = true)
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "json", matchIfMissing = true)
public class KafkaLinkUpdateConsumer {

    private final LinkUpdateProcessor linkUpdateProcessor;
    private final ProcessedUpdatesStore processedUpdatesStore;

    @KafkaListener(
            topics = "${app.kafka.topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "linkUpdatesKafkaListenerContainerFactory")
    public void consume(@Payload(required = false) LinkUpdate update) {
        if (update == null || !processedUpdatesStore.markProcessingStarted(update.id())) {
            log.atInfo()
                    .addKeyValue("event", "kafka_update_skipped_duplicate")
                    .addKeyValue("updateId", update == null ? null : update.id())
                    .log("Повторное Kafka-сообщение пропущено");
            return;
        }
        try {
            linkUpdateProcessor.process(update);
        } catch (RuntimeException e) {
            processedUpdatesStore.forget(update.id());
            throw e;
        }
        log.atInfo()
                .addKeyValue("event", "kafka_update_consumed")
                .addKeyValue("url", update.url())
                .addKeyValue("chats", update.tgChatIds())
                .log("Kafka-сообщение обработано");
    }
}
