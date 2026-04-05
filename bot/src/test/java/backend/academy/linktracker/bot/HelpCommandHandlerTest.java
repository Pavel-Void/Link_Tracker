package backend.academy.linktracker.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import backend.academy.linktracker.bot.telegram.HelpCommandHandler;
import backend.academy.linktracker.bot.telegram.TelegramCommand;
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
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

        Message msg = org.mockito.Mockito.mock(Message.class);
        Chat chat = org.mockito.Mockito.mock(Chat.class);
        org.mockito.Mockito.when(msg.chat()).thenReturn(chat);
        org.mockito.Mockito.when(chat.id()).thenReturn(100L);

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
