package io.github.pavelvoid.linktracker.scrapper.sender;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.dto.RawLinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventRepository;
import io.github.pavelvoid.linktracker.scrapper.properties.KafkaNotificationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaMessageSender implements MessageSender {

    private final OutboxEventRepository outboxRepository;
    private final KafkaNotificationProperties properties;
    private final ObjectMapper objectMapper;
    private final ScrapperMetrics metrics;

    @Override
    public void send(LinkUpdate update) {
        String topic = properties.getTopic();
        String key = update.id() == null ? "unknown" : update.id().toString();
        String payload = toPayload(update);

        long start = System.currentTimeMillis();
        try {
            outboxRepository.enqueue(topic, key, payload);
        } finally {
            metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - start);
        }

        log.atInfo()
                .addKeyValue("event", "outbox_event_saved")
                .addKeyValue("topic", topic)
                .addKeyValue("key", key)
                .log("Событие сохранено в outbox");
    }

    private String toPayload(LinkUpdate update) {
        try {
            String author = update.author() == null || update.author().isBlank() ? "unknown" : update.author();

            RawLinkUpdate raw = new RawLinkUpdate(
                    update.id(), update.url(), update.description(), author, update.tgChatIds(), update.eventId());
            return objectMapper.writeValueAsString(raw);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сериализовать RawLinkUpdate в JSON", e);
        }
    }
}
