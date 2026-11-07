package io.github.pavelvoid.linktracker.bot.telegram.tracking;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.TRACK;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.state.UserState;
import io.github.pavelvoid.linktracker.bot.telegram.state.UserStateStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TrackCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;
    private final UserStateStorage stateStorage;

    @Override
    public boolean supports(String command) {
        return TRACK.command().equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "track")
                .addKeyValue("chatId", chatId)
                .log("Начало отслеживания ссылки");
        stateStorage.setState(chatId, UserState.AWAITING_LINK);
        telegramBot.execute(new SendMessage(chatId, "Введите ссылку для отслеживания.\nДля отмены введите /cancel"));
    }
}
