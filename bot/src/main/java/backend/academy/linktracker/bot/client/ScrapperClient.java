package backend.academy.linktracker.bot.client;

import backend.academy.linktracker.bot.dto.AddLinkRequest;
import backend.academy.linktracker.bot.dto.LinkResponse;
import backend.academy.linktracker.bot.dto.ListLinksResponse;
import backend.academy.linktracker.bot.dto.RemoveLinkRequest;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import java.util.function.Supplier;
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
    private final Retry httpRetry;
    private final CircuitBreaker httpCircuitBreaker;

    public void registerChat(long chatId) {
        log.atInfo()
                .addKeyValue("event", "scrapper_register_chat")
                .addKeyValue("chatId", chatId)
                .log("Регистрация чата");

        Runnable call = Retry.decorateRunnable(
                httpRetry, CircuitBreaker.decorateRunnable(httpCircuitBreaker, () -> scrapperRestClient
                        .post()
                        .uri("/tg-chat/{id}", chatId)
                        .retrieve()
                        .toBodilessEntity()));

        call.run();
    }

    public ListLinksResponse getLinks(long chatId) {
        log.atInfo()
                .addKeyValue("event", "scrapper_get_links")
                .addKeyValue("chatId", chatId)
                .log("Получение списка ссылок");

        Supplier<ListLinksResponse> supplier = Retry.decorateSupplier(
                httpRetry, CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> scrapperRestClient
                        .get()
                        .uri("/links")
                        .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                        .retrieve()
                        .body(ListLinksResponse.class)));
        return supplier.get();
    }

    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_add_link")
                .addKeyValue("chatId", chatId)
                .addKeyValue("link", request.link())
                .log("Добавление ссылки");

        Supplier<LinkResponse> supplier = Retry.decorateSupplier(
                httpRetry, CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> scrapperRestClient
                        .post()
                        .uri("/links")
                        .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(LinkResponse.class)));
        return supplier.get();
    }

    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_remove_link")
                .addKeyValue("chatId", chatId)
                .addKeyValue("link", request.link())
                .log("Удаление ссылки");

        Supplier<LinkResponse> supplier = Retry.decorateSupplier(
                httpRetry, CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> scrapperRestClient
                        .method(HttpMethod.DELETE)
                        .uri("/links")
                        .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                        .body(request)
                        .retrieve()
                        .body(LinkResponse.class)));
        return supplier.get();
    }
}
