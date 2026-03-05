package backend.academy.linktracker.scrapper.controller;

import backend.academy.linktracker.scrapper.dto.AddLinkRequest;
import backend.academy.linktracker.scrapper.dto.LinkResponse;
import backend.academy.linktracker.scrapper.dto.ListLinksResponse;
import backend.academy.linktracker.scrapper.dto.RemoveLinkRequest;
import backend.academy.linktracker.scrapper.service.LinkService;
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

    private final LinkService linkService;

    @GetMapping
    public ResponseEntity<ListLinksResponse> getLinks(
        @RequestHeader(TG_CHAT_ID_HEADER) long chatId) {
        log.atInfo()
            .addKeyValue("event", "get_links")
            .addKeyValue("chatId", chatId)
            .log("Получение списка ссылок");
        return ResponseEntity.ok(linkService.getLinks(chatId));
    }

    @PostMapping
    public ResponseEntity<LinkResponse> addLink(
        @RequestHeader(TG_CHAT_ID_HEADER) long chatId,
        @RequestBody AddLinkRequest request) {
        log.atInfo()
            .addKeyValue("event", "add_link")
            .addKeyValue("chatId", chatId)
            .addKeyValue("link", request.link())
            .log("Добавление ссылки");
        return ResponseEntity.ok(linkService.addLink(chatId, request));
    }

    @DeleteMapping
    public ResponseEntity<LinkResponse> removeLink(
        @RequestHeader(TG_CHAT_ID_HEADER) long chatId,
        @RequestBody RemoveLinkRequest request) {
        log.atInfo()
            .addKeyValue("event", "remove_link")
            .addKeyValue("chatId", chatId)
            .addKeyValue("link", request.link())
            .log("Удаление ссылки");
        return ResponseEntity.ok(linkService.removeLink(chatId, request));
    }
}
