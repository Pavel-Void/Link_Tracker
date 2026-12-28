package io.github.pavelvoid.linktracker.bot.client;

import io.github.pavelvoid.linktracker.bot.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.bot.dto.LinkResponse;
import io.github.pavelvoid.linktracker.bot.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.bot.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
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
    private final BotMetrics metrics;

    public void registerChat(long chatId) {
        log.atInfo()
                .addKeyValue("event", "scrapper_register_chat")
                .addKeyValue("chatId", chatId)
                .log("Регистрация чата");

        long start = System.currentTimeMillis();
        try {
            Runnable call = Retry.decorateRunnable(
                    httpRetry, CircuitBreaker.decorateRunnable(httpCircuitBreaker, () -> scrapperRestClient
                            .post()
                            .uri("/tg-chat/{id}", chatId)
                            .retrieve()
                            .toBodilessEntity()));
            call.run();
        } finally {
            metrics.recordCommandDuration("scrapper_sync_api", "registerChat", System.currentTimeMillis() - start);
        }
    }

    public ListLinksResponse getLinks(long chatId, String tag, long after) {
        log.atInfo()
                .addKeyValue("event", "scrapper_get_links")
                .addKeyValue("chatId", chatId)
                .log("Получение списка ссылок");

        long start = System.currentTimeMillis();
        try {
            Supplier<ListLinksResponse> supplier = Retry.decorateSupplier(
                    httpRetry, CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> scrapperRestClient
                            .get()
                            .uri(builder -> builder.path("/links")
                                    .queryParam("limit", 20)
                                    .queryParam("after", after)
                                    .queryParam("tag", "{tag}")
                                    .build(tag == null ? "" : tag))
                            .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                            .retrieve()
                            .body(ListLinksResponse.class)));
            return supplier.get();
        } finally {
            metrics.recordCommandDuration("scrapper_sync_api", "getLinks", System.currentTimeMillis() - start);
        }
    }

    public LinkResponse addLink(long chatId, AddLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_add_link")
                .addKeyValue("chatId", chatId)
                .log("Добавление ссылки");

        long start = System.currentTimeMillis();
        try {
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
        } finally {
            metrics.recordCommandDuration("scrapper_sync_api", "addLink", System.currentTimeMillis() - start);
        }
    }

    public LinkResponse removeLink(long chatId, RemoveLinkRequest request) {
        log.atInfo()
                .addKeyValue("event", "scrapper_remove_link")
                .addKeyValue("chatId", chatId)
                .log("Удаление ссылки");

        long start = System.currentTimeMillis();
        try {
            Supplier<LinkResponse> supplier = Retry.decorateSupplier(
                    httpRetry, CircuitBreaker.decorateSupplier(httpCircuitBreaker, () -> scrapperRestClient
                            .method(HttpMethod.DELETE)
                            .uri("/links")
                            .header(TG_CHAT_ID_HEADER, String.valueOf(chatId))
                            .body(request)
                            .retrieve()
                            .body(LinkResponse.class)));
            return supplier.get();
        } finally {
            metrics.recordCommandDuration("scrapper_sync_api", "removeLink", System.currentTimeMillis() - start);
        }
    }
}
