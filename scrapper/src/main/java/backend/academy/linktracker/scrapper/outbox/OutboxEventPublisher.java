package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import java.util.concurrent.CompletableFuture;

public interface OutboxEventPublisher {
    CompletableFuture<Void> publishAsync(String topic, String key, LinkUpdate update);
}
