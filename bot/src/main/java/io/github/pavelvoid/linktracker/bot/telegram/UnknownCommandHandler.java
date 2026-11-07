package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class UnknownCommandHandler implements CommandHandler {

    private final TelegramBot telegramBot;

    @Override
    public boolean supports(String command) {
        return true;
    }

    @Override
    public void handle(Message message) {
        long chatId = message.chat().id();
        String text = message.text();

        log.atInfo()
                .addKeyValue("event", "command_handle")
                .addKeyValue("type", "unknown")
                .addKeyValue("chatId", chatId)
                .addKeyValue("command", text)
                .log("Обработка неизвестной команды");

        telegramBot.execute(new SendMessage(
                chatId, "Неизвестная команда. Воспользуйтесь /help, чтобы посмотреть список доступных команд."));
    }
}
