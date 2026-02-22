package backend.academy.linktracker.bot.telegram;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StartCommandHandler implements CommandHandler {

    private static final String COMMAND = "/start";

    private final TelegramBot telegramBot;

    @Override
    public boolean supports(String command) {
        return COMMAND.equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "start")
                .addKeyValue("chatId", chatId)
                .log("Handle start");
        telegramBot.execute(
                new SendMessage(chatId, "Добро пожаловать! Используйте /help, чтобы посмотреть доступные команды."));
    }
}
