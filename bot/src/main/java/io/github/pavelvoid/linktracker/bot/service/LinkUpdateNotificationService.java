package io.github.pavelvoid.linktracker.bot.service;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LinkUpdateNotificationService {

    private final TelegramBot telegramBot;
    private final BotMetrics metrics;

    public void dispatch(LinkUpdate update) {
        if (update.url() == null
                || update.tgChatIds() == null
                || update.tgChatIds().isEmpty()) {
            throw new IllegalArgumentException("Получено невалидное обновление");
        }

        String text = "Обновление по ссылке: " + update.url()
                + (update.description() != null ? "\n" + update.description() : "")
                + (update.author() != null ? "\nАвтор: " + update.author() : "")
                + (update.priority() != null ? "\nПриоритет: " + update.priority() : "");

        update.tgChatIds().forEach(chatId -> {
            telegramBot.execute(new SendMessage(chatId.toString(), text));
            metrics.incSentNotification();
        });

        log.atInfo()
                .addKeyValue("event", "notification_dispatched")
                .addKeyValue("url", update.url())
                .addKeyValue("chats", update.tgChatIds())
                .log("Уведомление отправлено в Telegram");
    }
}
