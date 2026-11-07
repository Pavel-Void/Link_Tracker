package io.github.pavelvoid.linktracker.scrapper;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.pavelvoid.linktracker.scrapper.sender.FallbackMessageSender;
import io.github.pavelvoid.linktracker.scrapper.sender.MessageSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {"app.notifications.transport=http", "spring.scheduling.enabled=false"})
class HttpTransportMessageSenderSelectionTest extends IntegrationTestBase {

    @Autowired
    private MessageSender messageSender;

    @Test
    void whenHttpTransportEnabled_usesHttpMessageSender() {
        assertThat(messageSender).isInstanceOf(FallbackMessageSender.class);
    }
}
