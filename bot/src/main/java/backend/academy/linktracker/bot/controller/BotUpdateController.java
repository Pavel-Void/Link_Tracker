package backend.academy.linktracker.bot.controller;

import backend.academy.linktracker.bot.dto.LinkUpdate;
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.request.SendMessage;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/updates")
@RequiredArgsConstructor
public class BotUpdateController {

    private final TelegramBot telegramBot;

    @PostMapping
    public ResponseEntity<Void> receiveUpdate(@Valid @RequestBody LinkUpdate update) {
        log.atInfo()
                .addKeyValue("event", "update_received")
                .addKeyValue("url", update.url())
                .addKeyValue("chats", update.tgChatIds())
                .log("Получено обновление от Scrapper");

        if (update.url() == null
                || update.tgChatIds() == null
                || update.tgChatIds().isEmpty()) {
            log.atWarn().addKeyValue("event", "update_invalid").log("Получено невалидное обновление");
            return ResponseEntity.badRequest().build();
        }

        String text = "Обновление по ссылке: " + update.url()
                + (update.description() != null ? "\n" + update.description() : "");

        update.tgChatIds().forEach(chatId -> telegramBot.execute(new SendMessage(chatId, text)));

        return ResponseEntity.ok().build();
    }
}
