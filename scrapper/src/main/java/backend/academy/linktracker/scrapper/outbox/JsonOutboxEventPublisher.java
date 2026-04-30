package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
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

    @Override
    public CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update) {
        return kafkaTemplate.send(topic, key, update).thenApply(ignored -> null);
    }
}
