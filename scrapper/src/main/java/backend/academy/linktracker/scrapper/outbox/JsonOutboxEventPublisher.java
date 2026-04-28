package backend.academy.linktracker.scrapper.outbox;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import java.util.concurrent.TimeUnit;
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
    public void publish(String topic, String key, LinkUpdate update) throws Exception {
        kafkaTemplate.send(topic, key, update).get(10, TimeUnit.SECONDS);
    }
}
