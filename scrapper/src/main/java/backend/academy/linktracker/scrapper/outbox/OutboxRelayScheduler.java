package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.OutboxProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "kafka", matchIfMissing = true)
public class OutboxRelayScheduler {

    private final OutboxEventRepository outboxRepository;
    private final OutboxEventPublisher outboxEventPublisher;
    private final OutboxProperties outboxProperties;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelayString = "${app.kafka.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        outboxRepository.requeueStuckInProgress(
                Duration.ofSeconds(outboxProperties.getRequeueInProgressAfterSeconds()));

        var events = outboxRepository.claimPendingBatch(outboxProperties.getBatchSize());
        if (events.isEmpty()) {
            return;
        }

        for (var event : events) {
            processEvent(event);
        }
    }

    private void processEvent(OutboxEventRepository.OutboxEvent event) {
        int nextAttempt = event.attempts() + 1;
        try {
            LinkUpdate update = objectMapper.readValue(event.payload(), LinkUpdate.class);
            outboxEventPublisher.publish(event.topic(), event.messageKey(), update);
            outboxRepository.markSent(event.id());
        } catch (Exception e) {
            if (nextAttempt >= outboxProperties.getMaxAttempts()) {
                outboxRepository.markDead(event.id(), nextAttempt, shorten(e.getMessage()));
                log.atError()
                        .addKeyValue("event", "outbox_delivery_dead")
                        .addKeyValue("outboxId", event.id())
                        .setCause(e)
                        .log("Событие outbox помечено как DEAD после исчерпания попыток");
                return;
            }

            Instant nextAttemptAt = Instant.now().plusMillis(outboxProperties.getRetryBackoffMs());
            outboxRepository.markRetry(event.id(), nextAttempt, nextAttemptAt, shorten(e.getMessage()));
            log.atWarn()
                    .addKeyValue("event", "outbox_delivery_retry")
                    .addKeyValue("outboxId", event.id())
                    .addKeyValue("attempt", nextAttempt)
                    .setCause(e)
                    .log("Не удалось доставить outbox-событие, запланирован повтор");
        }
    }

    private String shorten(String text) {
        if (text == null || text.isBlank()) {
            return "Unknown error";
        }
        return text.length() <= 1000 ? text : text.substring(0, 1000);
    }
}
