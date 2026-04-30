package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.OutboxProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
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

        List<BatchDispatch> dispatches = new ArrayList<>(events.size());
        for (var event : events) {
            dispatches.add(dispatch(event));
        }

        CompletableFuture.allOf(
                        dispatches.stream().map(BatchDispatch::awaitableFuture).toArray(CompletableFuture[]::new))
                .join();
        dispatches.forEach(this::completeDispatch);
    }

    private BatchDispatch dispatch(OutboxEventRepository.OutboxEvent event) {
        try {
            LinkUpdate update = objectMapper.readValue(event.payload(), LinkUpdate.class);
            CompletableFuture<Void> publishFuture =
                    outboxEventPublisher.publishAsync(event.topic(), event.messageKey(), update);
            return new BatchDispatch(event, publishFuture, publishFuture.exceptionally(_ -> null));
        } catch (Exception e) {
            CompletableFuture<Void> failed = new CompletableFuture<>();
            failed.completeExceptionally(e);
            return new BatchDispatch(event, failed, failed.exceptionally(_ -> null));
        }
    }

    private void completeDispatch(BatchDispatch dispatch) {
        OutboxEventRepository.OutboxEvent event = dispatch.event();
        int nextAttempt = event.attempts() + 1;
        try {
            dispatch.publishFuture().join();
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

    private record BatchDispatch(
            OutboxEventRepository.OutboxEvent event,
            CompletableFuture<Void> publishFuture,
            CompletableFuture<Void> awaitableFuture) {}

    private String shorten(String text) {
        if (text == null || text.isBlank()) {
            return "Unknown error";
        }
        return text.length() <= 1000 ? text : text.substring(0, 1000);
    }
}
