package io.github.pavelvoid.linktracker.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.telegram.HelpCommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.TelegramCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HelpCommandHandlerTest {

    @Mock
    TelegramBot telegramBot;

    @Test
    @DisplayName("/help: пользователь получает список команд")
    void help_sendsCommandList() {
        HelpCommandHandler handler = new HelpCommandHandler(telegramBot);

        Message msg = mock(Message.class);
        Chat chat = mock(Chat.class);
        when(msg.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(100L);

        handler.handle(msg);

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());

        String text = (String) captor.getValue().getParameters().get("text");
        assertThat(text).contains("Доступные команды");
        for (TelegramCommand c : TelegramCommand.values()) {
            assertThat(text).contains(c.command());
            assertThat(text).contains(c.description());
        }
    }
}
