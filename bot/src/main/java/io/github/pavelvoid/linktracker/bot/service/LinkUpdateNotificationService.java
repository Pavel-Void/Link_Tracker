package io.github.pavelvoid.linktracker.bot.service;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.dto.LinkUpdate;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import io.github.pavelvoid.linktracker.bot.telegram.TelegramText;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class LinkUpdateNotificationService {

    private final TelegramBot telegramBot;
    private final BotMetrics metrics;
    private final ProcessedUpdatesStore store;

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

        String eventKey = ProcessedUpdatesStore.eventKey(update);
        var parts = TelegramText.split(text);
        RuntimeException retry = null;
        for (Long chatId : update.tgChatIds()) {
            try {
                for (int i = 0; i < parts.size(); i++) {
                    String part = parts.get(i);
                    store.deliver(eventKey, chatId, i, () -> send(chatId, part));
                }
            } catch (RuntimeException e) {
                retry = e;
            }
        }
        if (retry != null) {
            throw retry;
        }
    }

    private void send(long chatId, String text) {
        var response = telegramBot.execute(new SendMessage(chatId, text));
        if (response.isOk()) {
            metrics.incSentNotification();
            return;
        }
        int code = response.errorCode();
        if (code == 400 || code == 403) {
            metrics.incRejectedNotification();
            log.warn("Telegram permanently rejected notification, status {}", code);
            return;
        }
        throw new IllegalStateException("Telegram delivery failed, status " + code);
    }
}
