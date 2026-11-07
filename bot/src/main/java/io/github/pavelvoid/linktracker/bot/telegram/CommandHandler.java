package io.github.pavelvoid.linktracker.bot.telegram;

import com.pengrad.telegrambot.model.Message;

public interface CommandHandler {
    boolean supports(String command);

    void handle(Message message);
}
