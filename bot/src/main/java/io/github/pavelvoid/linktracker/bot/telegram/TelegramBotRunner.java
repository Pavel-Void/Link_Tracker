package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.BotCommand;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.request.SetMyCommands;
import com.pengrad.telegrambot.response.BaseResponse;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import jakarta.annotation.PostConstruct;
import java.util.List;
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

    private int handleUpdates(List<Update> updates) {
        updates.forEach(u -> {
            try {
                if (u.message() != null) {
                    metrics.incTelegramRequests();
                }
                dispatcher.dispatch(u);
            } catch (Exception e) {
                log.atError()
                        .addKeyValue("event", "telegram_update_dispatch_failed")
                        .setCause(e)
                        .log("Ошибка при обработке апдейта Telegram");
            }
        });
        return UpdatesListener.CONFIRMED_UPDATES_ALL;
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
