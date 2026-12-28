package io.github.pavelvoid.linktracker.bot.service;

import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = "app.kafka", name = "serialization-format", havingValue = "json", matchIfMissing = true)
public class KafkaLinkUpdateConsumer {

    private final LinkUpdateProcessor linkUpdateProcessor;

    @KafkaListener(
            topics = "${app.kafka.topic}",
            groupId = "${app.kafka.group-id}",
            containerFactory = "linkUpdatesKafkaListenerContainerFactory")
    public void consume(@Payload(required = false) LinkUpdate update) {
        linkUpdateProcessor.process(update);
        log.atInfo().addKeyValue("event", "kafka_update_consumed").log("Kafka-сообщение обработано");
    }
}
