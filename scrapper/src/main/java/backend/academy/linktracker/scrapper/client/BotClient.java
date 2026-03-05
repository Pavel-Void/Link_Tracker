package backend.academy.linktracker.scrapper.client;

import backend.academy.linktracker.scrapper.dto.LinkUpdate;
import backend.academy.linktracker.scrapper.properties.BotClientProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class BotClient {

    private final RestClient restClient;

    public BotClient(BotClientProperties properties) {
        this.restClient = RestClient.builder()
            .baseUrl(properties.getBaseUrl())
            .build();
    }

    public void sendUpdate(LinkUpdate update) {
        log.atInfo()
            .addKeyValue("event", "bot_send_update")
            .addKeyValue("url", update.url())
            .addKeyValue("chats", update.tgChatIds())
            .log("Отправка обновления в Bot");
        restClient.post()
            .uri("/updates")
            .contentType(MediaType.APPLICATION_JSON)
            .body(update)
            .retrieve()
            .toBodilessEntity();
    }
}
