package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.state.UserStateStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CancelCommandHandler implements CommandHandler {

    private static final String COMMAND = "/cancel";

    private final TelegramBot telegramBot;
    private final UserStateStorage stateStorage;

    @Override
    public boolean supports(String command) {
        return COMMAND.equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "cancel")
                .addKeyValue("chatId", chatId)
                .log("Отмена текущей операции");
        stateStorage.clear(chatId);
        telegramBot.execute(new SendMessage(chatId, "Операция отменена."));
    }
}
