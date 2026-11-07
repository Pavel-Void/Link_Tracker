package io.github.pavelvoid.linktracker.scrapper.client;

import io.github.pavelvoid.linktracker.scrapper.dto.LinkUpdate;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
public interface BotClient {

    @PostExchange("/updates")
    void sendUpdate(@RequestBody LinkUpdate update);
}
