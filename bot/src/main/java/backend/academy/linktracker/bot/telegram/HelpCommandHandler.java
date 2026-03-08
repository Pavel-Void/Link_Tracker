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
public class HelpCommandHandler implements CommandHandler {

    private static final String COMMAND = "/help";

    private static final String HELP_TEXT = """
            Доступные команды:
            /start — начать работу и зарегистрироваться
            /help — показать список команд
            /track — добавить ссылку для отслеживания
            /untrack <ссылка> — удалить ссылку из отслеживания
            /list [тег] — показать список отслеживаемых ссылок (опционально фильтр по тегу)
            /cancel — отменить текущую операцию
            """;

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
                .addKeyValue("type", "help")
                .addKeyValue("chatId", chatId)
                .log("Обработка справки");
        telegramBot.execute(new SendMessage(chatId, HELP_TEXT));
    }
}
