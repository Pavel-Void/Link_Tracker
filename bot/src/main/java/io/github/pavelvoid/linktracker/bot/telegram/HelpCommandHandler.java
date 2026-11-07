package io.github.pavelvoid.linktracker.bot.telegram;

import static io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand.HELP;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class HelpCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;

    private static final String HELP_TEXT = buildHelpText();

    private static String buildHelpText() {
        StringBuilder sb = new StringBuilder("Доступные команды:\n");
        for (TelegramCommand c : TelegramCommand.values()) {
            sb.append(c.command()).append(" — ").append(c.description()).append('\n');
        }
        return sb.toString();
    }

    @Override
    public boolean supports(String command) {
        return HELP.command().equalsIgnoreCase(command);
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "help")
                .addKeyValue("chatId", chatId)
                .log("Обработка справки");
        telegramBot.execute(new SendMessage(chatId, HELP_TEXT));
    }
}
