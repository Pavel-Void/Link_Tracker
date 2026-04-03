package backend.academy.linktracker.bot.telegram;

import backend.academy.linktracker.bot.telegram.tracking.DialogHandler;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class CommandDispatcher {

    private final List<CommandHandler> handlers;
    private final UnknownCommandHandler unknownHandler;
    private final DialogHandler dialogHandler;

    public void dispatch(Update update) {
        Message message = update.message();
        if (message == null || message.text() == null) {
            return;
        }

        if (dialogHandler.handle(message)) {
            return;
        }

        String command = message.text().trim().split("\\s+", 2)[0];
        log.atInfo()
                .addKeyValue("event", "command_received")
                .addKeyValue("command", command)
                .addKeyValue("chatId", message.chat().id())
                .log("Команда получена");
        handlers.stream()
                .filter(handler -> !(handler instanceof UnknownCommandHandler))
                .filter(handler -> handler.supports(command))
                .findFirst()
                .orElse(unknownHandler)
                .handle(message);
    }
}
