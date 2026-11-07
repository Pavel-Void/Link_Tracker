package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import io.github.pavelvoid.linktracker.bot.telegram.tracking.DialogHandler;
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
    private final BotMetrics metrics;

    public void dispatch(Update update) {
        Message message = update.message();
        if (message == null || message.text() == null) {
            return;
        }

        if (dialogHandler.handle(message)) {
            metrics.recordCommandDuration("command", "dialog", 0);
            return;
        }

        String command = message.text().trim().split("\\s+", 2)[0];
        log.atInfo()
                .addKeyValue("event", "command_received")
                .addKeyValue("command", command)
                .addKeyValue("chatId", message.chat().id())
                .log("Команда получена");

        metrics.incCommandRequest(command);

        CommandHandler handler = handlers.stream()
                .filter(h -> !(h instanceof UnknownCommandHandler))
                .filter(h -> h.supports(command))
                .findFirst()
                .orElse(unknownHandler);

        long start = System.currentTimeMillis();
        handler.handle(message);
        metrics.recordCommandDuration("command", command, System.currentTimeMillis() - start);
    }
}
