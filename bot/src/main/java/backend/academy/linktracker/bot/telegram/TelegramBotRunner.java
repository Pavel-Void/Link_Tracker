package backend.academy.linktracker.bot.telegram;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.BotCommand;
import com.pengrad.telegrambot.model.Update;
import com.pengrad.telegrambot.request.SetMyCommands;
import com.pengrad.telegrambot.response.BaseResponse;
import jakarta.annotation.PostConstruct;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TelegramBotRunner {

    private final TelegramBot telegramBot;
    private final CommandDispatcher dispatcher;

    @PostConstruct
    void init() {
        setMyCommands();
        telegramBot.setUpdatesListener(this::handleUpdates);
    }

    private int handleUpdates(List<Update> updates) {
        updates.forEach(dispatcher::dispatch);
        return UpdatesListener.CONFIRMED_UPDATES_ALL;
    }

    private void setMyCommands() {
        BaseResponse response = telegramBot.execute(new SetMyCommands(
                new BotCommand("/start", "Начало работы"),
                new BotCommand("/help", "Список команд"),
                new BotCommand("/track", "Добавить ссылку для отслеживания"),
                new BotCommand("/untrack", "Удалить ссылку из отслеживания"),
                new BotCommand("/list", "Список отслеживаемых ссылок"),
                new BotCommand("/cancel", "Отменить текущую операцию")));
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
