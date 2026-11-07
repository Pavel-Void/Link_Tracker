package io.github.pavelvoid.linktracker.scrapper.sender;

import io.github.pavelvoid.linktracker.scrapper.client.BotClient;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.notifications", name = "transport", havingValue = "http")
public class HttpMessageSender implements MessageSender {

    private final BotClient botClient;

    @Override
    public void send(LinkUpdate update) {
        botClient.sendUpdate(update);
    }
}
