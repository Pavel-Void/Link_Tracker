package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.outbox.OutboxEventRepository;
import io.github.pavelvoid.linktracker.scrapper.properties.KafkaNotificationProperties;
import io.github.pavelvoid.linktracker.scrapper.sender.KafkaMessageSender;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class KafkaMessageSenderTest {

    @Test
    void send_savesJsonPayloadIntoOutbox() throws Exception {
        String topic = "link.raw-updates";
        OutboxEventRepository outboxRepository = Mockito.mock(OutboxEventRepository.class);
        ScrapperMetrics metrics = Mockito.mock(ScrapperMetrics.class);

        KafkaNotificationProperties properties = new KafkaNotificationProperties();
        properties.setTopic(topic);

        ObjectMapper objectMapper = new ObjectMapper();
        KafkaMessageSender sender = new KafkaMessageSender(outboxRepository, properties, objectMapper, metrics);

        long id = System.nanoTime();
        LinkUpdate update =
                new LinkUpdate(id, "https://github.com/acme/repo", "new release", "author", List.of(1L, 2L));

        sender.send(update);

        String expectedKey = Long.toString(id);
        String expectedPayload = objectMapper.writeValueAsString(
                new LinkUpdate(id, "https://github.com/acme/repo", "new release", "author", List.of(1L, 2L)));

        verify(outboxRepository).enqueue(eq(topic), eq(expectedKey), eq(expectedPayload));
        assertThat(expectedPayload).contains("\"id\":" + id).contains("\"tgChatIds\":[1,2]");
    }
}
