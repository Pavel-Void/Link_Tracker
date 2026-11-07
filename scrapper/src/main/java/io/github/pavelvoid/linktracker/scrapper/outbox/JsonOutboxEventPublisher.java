package io.github.pavelvoid.linktracker.scrapper.outbox;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "json", matchIfMissing = true)
public class JsonOutboxEventPublisher implements OutboxEventPublisher {

    private final KafkaTemplate<String, LinkUpdate> kafkaTemplate;
    private final ScrapperMetrics metrics;

    @Override
    public CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update) {
        long start = System.currentTimeMillis();
        return kafkaTemplate
                .send(topic, key, update)
                .thenAccept(ignored -> {})
                .whenComplete((ignored, ex) ->
                        metrics.recordRequestDuration("external_source", "kafka", System.currentTimeMillis() - start));
    }
}
