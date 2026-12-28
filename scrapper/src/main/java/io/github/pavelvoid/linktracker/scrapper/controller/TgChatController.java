package io.github.pavelvoid.linktracker.scrapper.controller;

import io.github.pavelvoid.linktracker.scrapper.exception.ChatAlreadyRegisteredException;
import io.github.pavelvoid.linktracker.scrapper.exception.ChatNotFoundException;
import io.github.pavelvoid.linktracker.scrapper.metrics.ScrapperMetrics;
import io.github.pavelvoid.linktracker.scrapper.service.ChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/tg-chat")
@RequiredArgsConstructor
public class TgChatController {

    private static final String EVENT = "event";
    private static final String CHAT_ID = "chatId";

    private final io.github.pavelvoid.linktracker.scrapper.service.cache.LinksCacheService cache;
    private final ChatService chatService;
    private final ScrapperMetrics metrics;

    @PostMapping("/{id}")
    public ResponseEntity<Void> registerChat(@PathVariable long id) {
        metrics.incApiRequest("tg_chat_register");

        if (chatService.isRegistered(id)) {
            log.atWarn()
                    .addKeyValue(EVENT, "register_chat_conflict")
                    .addKeyValue(CHAT_ID, id)
                    .log("Чат уже зарегистрирован");
            throw new ChatAlreadyRegisteredException("Чат уже зарегистрирован");
        }
        log.atInfo()
                .addKeyValue(EVENT, "register_chat")
                .addKeyValue(CHAT_ID, id)
                .log("Регистрация чата");
        chatService.register(id);
        cache.invalidateCache(id);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteChat(@PathVariable long id) {
        metrics.incApiRequest("tg_chat_delete");

        if (!chatService.isRegistered(id)) {
            log.atWarn()
                    .addKeyValue(EVENT, "delete_chat_not_found")
                    .addKeyValue(CHAT_ID, id)
                    .log("Чат не найден при удалении");
            throw new ChatNotFoundException("Чат не существует");
        }
        log.atInfo().addKeyValue(EVENT, "delete_chat").addKeyValue(CHAT_ID, id).log("Удаление чата");
        chatService.delete(id);
        cache.invalidateCache(id);
        return ResponseEntity.ok().build();
    }
}
