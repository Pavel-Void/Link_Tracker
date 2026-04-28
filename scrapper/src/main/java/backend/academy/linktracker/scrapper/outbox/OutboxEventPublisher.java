package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;

public interface OutboxEventPublisher {
    void publish(String topic, String key, LinkUpdate update) throws Exception;
}
