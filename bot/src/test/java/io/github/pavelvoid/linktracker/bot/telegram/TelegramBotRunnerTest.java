package io.github.pavelvoid.linktracker.bot.telegram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.UpdatesListener;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import java.util.List;
import org.junit.jupiter.api.Test;

class TelegramBotRunnerTest {
    @Test
    void retriesOnlyFailedChatFromFirstUnconfirmedOffset() {
        var dispatcher = mock(CommandDispatcher.class);
        var runner = new TelegramBotRunner(mock(TelegramBot.class), dispatcher, mock(BotMetrics.class));
        Update first = update(10, 1L);
        Update failed = update(11, 1L);
        Update blocked = update(12, 1L);
        Update independent = update(13, 2L);
        doThrow(new IllegalStateException()).doNothing().when(dispatcher).dispatch(failed);
        try {
            assertEquals(10, runner.handleUpdates(List.of(first, failed, blocked, independent)));
            verify(dispatcher, never()).dispatch(blocked);
            verify(dispatcher).dispatch(independent);
            assertEquals(
                    UpdatesListener.CONFIRMED_UPDATES_ALL, runner.handleUpdates(List.of(failed, blocked, independent)));
            verify(dispatcher).dispatch(blocked);
            verify(dispatcher).dispatch(independent);
        } finally {
            runner.stop();
        }
    }

    private static Update update(int id, long chatId) {
        var update = mock(Update.class);
        var message = mock(Message.class);
        var chat = mock(Chat.class);
        when(update.updateId()).thenReturn(id);
        when(update.message()).thenReturn(message);
        when(message.text()).thenReturn("/list");
        when(message.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(chatId);
        return update;
    }
}
