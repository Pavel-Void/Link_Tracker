package io.github.pavelvoid.linktracker.scrapper.controller;

import io.github.pavelvoid.linktracker.scrapper.dto.AddLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.dto.LinkResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.scrapper.dto.RemoveLinkRequest;
import io.github.pavelvoid.linktracker.scrapper.exception.ChatNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.service.ChatService;
import io.github.pavelvoid.linktracker.scrapper.service.LinkService;
import io.github.pavelvoid.linktracker.scrapper.service.cache.LinksCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/links")
@RequiredArgsConstructor
public class LinksController {

    private static final String TG_CHAT_ID_HEADER = "Tg-Chat-Id";
    private static final String EVENT = "event";
    private static final String CHAT_ID = "chatId";
    private static final String LINK = "link";

    private final LinkService linkService;
    private final ChatService chatService;
    private final LinksCacheService linksCacheService;
    private final ScrapperMetrics metrics;

    @GetMapping
    public ResponseEntity<ListLinksResponse> getLinks(@RequestHeader(TG_CHAT_ID_HEADER) long chatId) {
        metrics.incApiRequest("links_get");

        log.atInfo()
                .addKeyValue(EVENT, "get_links")
                .addKeyValue(CHAT_ID, chatId)
                .log("Получение списка ссылок");

        ListLinksResponse cachedResponse = linksCacheService.getFromCache(chatId);
        if (cachedResponse != null) {
            return ResponseEntity.ok(cachedResponse);
        }

        ListLinksResponse response = linkService.getLinks(chatId);

        linksCacheService.putInCache(chatId, response);

        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<LinkResponse> addLink(
            @RequestHeader(TG_CHAT_ID_HEADER) long chatId, @RequestBody AddLinkRequest request) {
        metrics.incApiRequest("links_add");

        if (!chatService.isRegistered(chatId)) {
            log.atWarn()
                    .addKeyValue(EVENT, "add_link_chat_not_found")
                    .addKeyValue(CHAT_ID, chatId)
                    .addKeyValue(LINK, request.link())
                    .log("Попытка добавить ссылку в незарегистрированный чат");
            throw new ChatNotFoundException("Чат не существует");
        }
        log.atInfo()
                .addKeyValue(EVENT, "add_link")
                .addKeyValue(CHAT_ID, chatId)
                .addKeyValue(LINK, request.link())
                .log("Добавление ссылки");

        LinkResponse response = linkService.addLink(chatId, request);

        linksCacheService.invalidateCache(chatId);

        return ResponseEntity.ok(response);
    }

    @DeleteMapping
    public ResponseEntity<LinkResponse> removeLink(
            @RequestHeader(TG_CHAT_ID_HEADER) long chatId, @RequestBody RemoveLinkRequest request) {
        metrics.incApiRequest("links_remove");

        if (!chatService.isRegistered(chatId)) {
            log.atWarn()
                    .addKeyValue(EVENT, "remove_link_chat_not_found")
                    .addKeyValue(CHAT_ID, chatId)
                    .addKeyValue(LINK, request.link())
                    .log("Попытка удалить ссылку из незарегистрированного чата");
            throw new ChatNotFoundException("Чат не существует");
        }
        log.atInfo()
                .addKeyValue(EVENT, "remove_link")
                .addKeyValue(CHAT_ID, chatId)
                .addKeyValue(LINK, request.link())
                .log("Удаление ссылки");

        LinkResponse response = linkService.removeLink(chatId, request);

        linksCacheService.invalidateCache(chatId);

        return ResponseEntity.ok(response);
    }
}
