package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.model.BotCommand;
import java.util.Arrays;
import java.util.List;

public enum TelegramCommand {
    START("/start", "Начало работы"),
    HELP("/help", "Список команд"),
    TRACK("/track", "Добавить ссылку для отслеживания"),
    UNTRACK("/untrack", "Удалить ссылку из отслеживания"),
    LIST("/list", "Список отслеживаемых ссылок"),
    CANCEL("/cancel", "Отменить текущую операцию");

    private final String command;
    private final String description;

    TelegramCommand(String command, String description) {
        this.command = command;
        this.description = description;
    }

    public String command() {
        return command;
    }

    public String description() {
        return description;
    }

    public BotCommand toBotCommand() {
        return new BotCommand(command, description);
    }

    public static List<BotCommand> botCommands() {
        return Arrays.stream(values()).map(TelegramCommand::toBotCommand).toList();
    }
}
