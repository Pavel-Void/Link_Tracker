package io.github.pavelvoid.linktracker.scrapper.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.properties.OutboxProperties;
import io.github.pavelvoid.linktracker.scrapper.sender.HttpMessageSender;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelayScheduler {

    private final OutboxEventRepository outboxRepository;
    private final OutboxEventPublisher outboxEventPublisher;
    private final OutboxProperties outboxProperties;
    private final ObjectMapper objectMapper;
    private final ScrapperMetrics metrics;
    private HttpMessageSender httpMessageSender;

    @Autowired(required = false)
    public void setHttpMessageSender(HttpMessageSender httpMessageSender) {
        this.httpMessageSender = httpMessageSender;
    }

    @org.springframework.beans.factory.annotation.Value("${app.kafka.outbox.retention-days:7}")
    private int retentionDays;

    @Scheduled(fixedDelay = 600000, initialDelay = 600000)
    public void purgeSent() {
        outboxRepository.deleteExpiredSent(retentionDays);
    }

    @Scheduled(fixedDelayString = "${app.kafka.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        long t1 = System.currentTimeMillis();
        try {
            outboxRepository.requeueStuckInProgress(
                    Duration.ofSeconds(outboxProperties.getRequeueInProgressAfterSeconds()));
        } finally {
            metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - t1);
        }

        long t2 = System.currentTimeMillis();
        List<OutboxEventRepository.OutboxEvent> events;
        try {
            events = outboxRepository.claimPendingBatch(outboxProperties.getBatchSize());
        } finally {
            metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - t2);
        }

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
            if (httpMessageSender != null) {
                try {
                    httpMessageSender.send(update);
                    return completedDispatch(event);
                } catch (RuntimeException httpFailure) {
                    log.atWarn()
                            .addKeyValue("event", "outbox_http_delivery_fallback")
                            .addKeyValue("outboxId", event.id())
                            .setCause(httpFailure)
                            .log("HTTP доставка не удалась; используется Kafka fallback");
                }
            }
            CompletableFuture<Void> publishFuture =
                    outboxEventPublisher.publishAsync(event.topic(), event.messageKey(), update);
            return new BatchDispatch(event, publishFuture, publishFuture.exceptionally(_ -> null));
        } catch (Exception e) {
            CompletableFuture<Void> failed = new CompletableFuture<>();
            failed.completeExceptionally(e);
            return new BatchDispatch(event, failed, failed.exceptionally(_ -> null));
        }
    }

    private BatchDispatch completedDispatch(OutboxEventRepository.OutboxEvent event) {
        CompletableFuture<Void> completed = CompletableFuture.completedFuture(null);
        return new BatchDispatch(event, completed, completed);
    }

    private void completeDispatch(BatchDispatch dispatch) {
        OutboxEventRepository.OutboxEvent event = dispatch.event();
        int nextAttempt = event.attempts() + 1;
        try {
            dispatch.publishFuture().join();

            long t1 = System.currentTimeMillis();
            try {
                if (outboxRepository.markSent(event.id(), event.leaseAt()) == 0) {
                    log.atWarn()
                            .addKeyValue("event", "outbox_stale_completion")
                            .addKeyValue("outboxId", event.id())
                            .log("Outbox lease expired before delivery completion was recorded");
                    return;
                }
            } finally {
                metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - t1);
            }

            log.atInfo()
                    .addKeyValue("event", "outbox_delivery_success")
                    .addKeyValue("outboxId", event.id())
                    .addKeyValue("topic", event.topic())
                    .log("Событие outbox успешно доставлено");
        } catch (Exception e) {
            if (nextAttempt >= outboxProperties.getMaxAttempts()) {
                long t2 = System.currentTimeMillis();
                try {
                    if (outboxRepository.markDead(event.id(), event.leaseAt(), nextAttempt, shorten(e.getMessage()))
                            == 0) {
                        logStaleCompletion(event);
                        return;
                    }
                } finally {
                    metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - t2);
                }

                log.atError()
                        .addKeyValue("event", "outbox_delivery_dead")
                        .addKeyValue("outboxId", event.id())
                        .setCause(e)
                        .log("Событие outbox помечено как DEAD после исчерпания попыток");
                return;
            }

            Instant nextAttemptAt = Instant.now().plusMillis(outboxProperties.getRetryBackoffMs());

            long t3 = System.currentTimeMillis();
            try {
                if (outboxRepository.markRetry(
                                event.id(), event.leaseAt(), nextAttempt, nextAttemptAt, shorten(e.getMessage()))
                        == 0) {
                    logStaleCompletion(event);
                    return;
                }
            } finally {
                metrics.recordRequestDuration("database", "notification_outbox", System.currentTimeMillis() - t3);
            }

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

    private void logStaleCompletion(OutboxEventRepository.OutboxEvent event) {
        log.atWarn()
                .addKeyValue("event", "outbox_stale_completion")
                .addKeyValue("outboxId", event.id())
                .log("Outbox lease expired before delivery completion was recorded");
    }
}
