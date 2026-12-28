package io.github.pavelvoid.linktracker.bot.telegram;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.BotCommand;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.request.SetMyCommands;
import com.pengrad.telegrambot.response.BaseResponse;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.telegram", name = "polling-enabled", havingValue = "true", matchIfMissing = true)
public class TelegramBotRunner {

    private final TelegramBot telegramBot;
    private final CommandDispatcher dispatcher;
    private final BotMetrics metrics;

    @PostConstruct
    void init() {
        try {
            setMyCommands();
        } catch (Exception e) {
            log.atWarn()
                    .addKeyValue("event", "set_my_commands_failed")
                    .setCause(e)
                    .log("Не удалось задать команды бота (Telegram недоступен). Продолжаем запуск без setMyCommands()");
        }

        telegramBot.setUpdatesListener(this::handleUpdates);
    }

    private final ExecutorService workers = Executors.newFixedThreadPool(8);
    private final Cache<Integer, Boolean> completed = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofHours(24))
            .build();

    @PreDestroy
    void stop() {
        telegramBot.removeGetUpdatesListener();
        workers.shutdown();
    }

    int handleUpdates(List<Update> updates) {
        Map<Long, CompletableFuture<Boolean>> tails = new HashMap<>();
        for (Update update : updates) {
            if (update.message() == null || update.message().text() == null) {
                completed.put(update.updateId(), true);
                continue;
            }
            long chat = update.message().chat().id();
            var previous = tails.getOrDefault(chat, CompletableFuture.completedFuture(true));
            tails.put(chat, previous.thenApplyAsync(ok -> ok && dispatchOnce(update), workers));
        }
        CompletableFuture.allOf(tails.values().toArray(CompletableFuture[]::new))
                .join();
        int confirmed = UpdatesListener.CONFIRMED_UPDATES_NONE;
        for (Update update : updates) {
            if (completed.getIfPresent(update.updateId()) == null) return confirmed;
            confirmed = update.updateId();
        }
        return UpdatesListener.CONFIRMED_UPDATES_ALL;
    }

    private boolean dispatchOnce(Update update) {
        if (completed.getIfPresent(update.updateId()) != null) return true;
        try {
            metrics.incTelegramRequests();
            dispatcher.dispatch(update);
            completed.put(update.updateId(), true);
            return true;
        } catch (RuntimeException e) {
            log.error("Telegram update failed, updateId={}", update.updateId(), e);
            return false;
        }
    }

    private void setMyCommands() {
        var commands = TelegramCommand.botCommands().toArray(BotCommand[]::new);

        BaseResponse response = telegramBot.execute(new SetMyCommands(commands));
        if (!response.isOk()) {
            log.atWarn()
                    .addKeyValue("event", "set_my_commands")
                    .addKeyValue("statusCode", response.errorCode())
                    .addKeyValue("description", response.description())
                    .log("Не удалось задать команды");
        } else {
            log.atInfo()
                    .addKeyValue("event", "set_my_commands")
                    .addKeyValue("status", "ok")
                    .log("Набор команд установлен");
        }
    }
}
