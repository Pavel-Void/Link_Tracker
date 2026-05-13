package backend.academy.linktracker.scrapper;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.outbox.OutboxEventRepository;
import backend.academy.linktracker.scrapper.sender.FallbackMessageSender;
import backend.academy.linktracker.scrapper.sender.MessageSender;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.wiremock.spring.EnableWireMock;

@EnableWireMock
@TestPropertySource(properties = {
    "app.notifications.transport=http",
    "app.http.retry.max-attempts=1"
})
class FallbackMessageSenderTest extends IntegrationTestBase {

    @Autowired
    private MessageSender messageSender;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @Test
    void whenHttpTransportFails_fallbackToKafkaOutbox() {
        stubFor(post(urlPathEqualTo("/updates"))
            .willReturn(aResponse().withStatus(500)));

        LinkUpdate update = new LinkUpdate(1L, "https://example.com", "desc", List.of(10L));

        messageSender.send(update);

        assertThat(messageSender).isInstanceOf(FallbackMessageSender.class);
        assertThat(outboxRepository.claimPendingBatch(10)).hasSize(1);
    }
}
