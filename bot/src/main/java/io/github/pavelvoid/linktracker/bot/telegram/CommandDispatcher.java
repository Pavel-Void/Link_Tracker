package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import io.github.pavelvoid.linktracker.bot.telegram.tracking.DialogHandler;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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

        long start = System.nanoTime();
        String label = "dialog";
        try {
            if (dialogHandler.handle(message)) return;
            String command = message.text().trim().split("\\s+", 2)[0];
            label = "unknown";
            for (TelegramCommand known : TelegramCommand.values()) {
                if (known.command().equalsIgnoreCase(command)) {
                    label = known.command();
                    break;
                }
            }
            metrics.incCommandRequest(label);
            handlers.stream()
                    .filter(h -> !(h instanceof UnknownCommandHandler))
                    .filter(h -> h.supports(command))
                    .findFirst()
                    .orElse(unknownHandler)
                    .handle(message);
        } finally {
            metrics.recordCommandDuration("command", label, (System.nanoTime() - start) / 1_000_000L);
        }
    }
}
