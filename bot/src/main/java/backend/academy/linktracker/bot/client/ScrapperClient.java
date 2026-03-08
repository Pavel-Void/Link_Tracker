package backend.academy.linktracker.bot.client;

import backend.academy.linktracker.bot.dto.AddLinkRequest;
import backend.academy.linktracker.bot.dto.LinkResponse;
import backend.academy.linktracker.bot.dto.ListLinksResponse;
import backend.academy.linktracker.bot.dto.RemoveLinkRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScrapperClient {

    private static final String TG_CHAT_ID_HEADER = "Tg-Chat-Id";

    private final RestClient scrapperRestClient;

    public void registerChat(long chatId) {
        log.atInfo()
                .addKeyValue("event", "scrapper_register_chat")
                .addKeyValue("chatId", chatId)
                .log("Регистрация чата");
        scrapperRestClient.post().uri("/tg-chat/{id}", chatId).retrieve().toBodilessEntity();
    }

    public ListLinksResponse getLinks(long chatId) {
        log.atInfo()
                .addKeyValue("event", "scrapper_get_links")
                .addKeyValue("chatId", chatId)
                .log("Получение списка ссылок");
        return scrapperRestClient
                .get()
                .uri("/links")
                .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                .retrieve()
                .body(ListLinksResponse.class);
    }

    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_add_link")
                .addKeyValue("chatId", chatId)
                .addKeyValue("link", request.link())
                .log("Добавление ссылки");
        return scrapperRestClient
                .post()
                .uri("/links")
                .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(LinkResponse.class);
    }

    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_remove_link")
                .addKeyValue("chatId", chatId)
                .addKeyValue("link", request.link())
                .log("Удаление ссылки");
        return scrapperRestClient
                .method(HttpMethod.DELETE)
                .uri("/links")
                .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                .body(request)
                .retrieve()
                .body(LinkResponse.class);
    }
}
