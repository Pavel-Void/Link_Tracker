package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventPublisher;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventRepository;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxRelayScheduler;
import io.github.pavelvoid.linktracker.scrapper.properties.OutboxProperties;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class OutboxRelaySchedulerTest {

    private OutboxEventRepository repository;
    private OutboxEventPublisher publisher;
    private ObjectMapper objectMapper;
    private OutboxRelayScheduler scheduler;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(OutboxEventRepository.class);
        publisher = Mockito.mock(OutboxEventPublisher.class);
        OutboxProperties properties = new OutboxProperties();
        properties.setBatchSize(10);
        properties.setMaxAttempts(3);
        properties.setRetryBackoffMs(1000);
        properties.setRequeueInProgressAfterSeconds(300);
        objectMapper = new ObjectMapper();
        when(publisher.publishAsync(Mockito.anyString(), Mockito.anyString(), Mockito.any()))
                .thenReturn(CompletableFuture.completedFuture(null));

        ScrapperMetrics metrics = Mockito.mock(ScrapperMetrics.class);

        scheduler = new OutboxRelayScheduler(repository, publisher, properties, objectMapper, metrics);
    }

    @Test
    @DisplayName("Outbox relay: успешно публикует событие и помечает его SENT")
    void publishPendingEvents_success_marksSent() throws Exception {
        LinkUpdate update = new LinkUpdate(1L, "https://github.com/acme/repo", "new commit", "author", List.of(100L));
        String payload = objectMapper.writeValueAsString(update);

        var event = new OutboxEventRepository.OutboxEvent(10L, "link.raw-updates", "1", payload, 0);

        when(repository.claimPendingBatch(anyInt())).thenReturn(List.of(event));

        scheduler.publishPendingEvents();

        verify(repository).requeueStuckInProgress(Duration.ofSeconds(300));
        verify(publisher).publishAsync(eq("link.raw-updates"), eq("1"), eq(update));
        verify(repository).markSent(10L);
    }

    @Test
    @DisplayName("Outbox relay: при ошибке публикации до лимита попыток планирует retry")
    void publishPendingEvents_publishFailsBeforeLimit_marksRetry() throws Exception {
        LinkUpdate update = new LinkUpdate(2L, "https://github.com/acme/repo", "new commit", "author", List.of(100L));
        String payload = objectMapper.writeValueAsString(update);

        var event = new OutboxEventRepository.OutboxEvent(20L, "link.raw-updates", "2", payload, 0);

        when(repository.claimPendingBatch(anyInt())).thenReturn(List.of(event));
        when(publisher.publishAsync(eq("link.raw-updates"), eq("2"), eq(update)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka unavailable")));

        scheduler.publishPendingEvents();

        ArgumentCaptor<Integer> attemptsCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(repository).markRetry(eq(20L), attemptsCaptor.capture(), Mockito.any(), Mockito.contains("Kafka"));
        assertThat(attemptsCaptor.getValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("Outbox relay: при исчерпании попыток помечает событие DEAD")
    void publishPendingEvents_publishFailsOnLastAttempt_marksDead() throws Exception {
        LinkUpdate update = new LinkUpdate(3L, "https://github.com/acme/repo", "new commit", "author", List.of(100L));
        String payload = objectMapper.writeValueAsString(update);

        var event = new OutboxEventRepository.OutboxEvent(30L, "link.raw-updates", "3", payload, 2);

        when(repository.claimPendingBatch(anyInt())).thenReturn(List.of(event));
        when(publisher.publishAsync(eq("link.raw-updates"), eq("3"), eq(update)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka unavailable")));

        scheduler.publishPendingEvents();

        verify(repository).markDead(eq(30L), eq(3), Mockito.contains("Kafka"));
    }

    @Test
    @DisplayName("Outbox relay: битый JSON payload после исчерпания попыток помечается DEAD")
    void publishPendingEvents_invalidJsonOnLastAttempt_marksDead() {
        var event = new OutboxEventRepository.OutboxEvent(40L, "link.raw-updates", "4", "not-json", 2);

        when(repository.claimPendingBatch(anyInt())).thenReturn(List.of(event));

        scheduler.publishPendingEvents();

        verify(repository).markDead(eq(40L), eq(3), Mockito.anyString());
    }

    @Test
    @DisplayName("Outbox relay: запускает отправку батчем (асинхронно) для всех событий")
    void publishPendingEvents_batchDispatchesAllEventsBeforeCompletion() throws Exception {
        LinkUpdate first = new LinkUpdate(11L, "https://github.com/acme/repo-1", "a", "author", List.of(100L));
        LinkUpdate second = new LinkUpdate(12L, "https://github.com/acme/repo-2", "b", "author", List.of(100L));
        var event1 = new OutboxEventRepository.OutboxEvent(
                101L, "link.raw-updates", "11", objectMapper.writeValueAsString(first), 0);
        var event2 = new OutboxEventRepository.OutboxEvent(
                102L, "link.raw-updates", "12", objectMapper.writeValueAsString(second), 0);
        var firstFuture = new CompletableFuture<Void>();
        var secondFuture = new CompletableFuture<Void>();

        when(repository.claimPendingBatch(anyInt())).thenReturn(List.of(event1, event2));
        when(publisher.publishAsync(eq("link.raw-updates"), eq("11"), eq(first)))
                .thenReturn(firstFuture);
        when(publisher.publishAsync(eq("link.raw-updates"), eq("12"), eq(second)))
                .thenReturn(secondFuture);

        Thread schedulerThread = new Thread(scheduler::publishPendingEvents);
        schedulerThread.start();

        Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            verify(publisher).publishAsync(eq("link.raw-updates"), eq("11"), eq(first));
            verify(publisher).publishAsync(eq("link.raw-updates"), eq("12"), eq(second));
        });
        verify(repository, Mockito.never()).markSent(101L);
        verify(repository, Mockito.never()).markSent(102L);

        firstFuture.complete(null);
        secondFuture.complete(null);
        schedulerThread.join();

        verify(repository).markSent(101L);
        verify(repository).markSent(102L);
    }
}
