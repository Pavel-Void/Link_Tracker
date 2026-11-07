package io.github.pavelvoid.linktracker.scrapper.outbox;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import java.util.concurrent.CompletableFuture;

public interface OutboxEventPublisher {
    CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update);
}
