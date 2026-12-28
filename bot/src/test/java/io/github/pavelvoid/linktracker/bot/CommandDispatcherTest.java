package io.github.pavelvoid.linktracker.bot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import io.github.pavelvoid.linktracker.bot.metrics.BotMetrics;
import io.github.pavelvoid.linktracker.bot.telegram.CommandDispatcher;
import io.github.pavelvoid.linktracker.bot.telegram.CommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.UnknownCommandHandler;
import io.github.pavelvoid.linktracker.bot.telegram.tracking.DialogHandler;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandDispatcherTest {

    @Test
    void startCommand_dispatchesToStartHandler() {
        CommandHandler start = mock(CommandHandler.class);
        CommandHandler help = mock(CommandHandler.class);
        UnknownCommandHandler unknown = mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = mock(DialogHandler.class);
        BotMetrics metrics = mock(BotMetrics.class);

        when(start.supports("/start")).thenReturn(true);
        when(help.supports("/start")).thenReturn(false);
        when(dialogHandler.handle(any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler, metrics);

        Update update = updateWithText("/start");
        dispatcher.dispatch(update);

        verify(start).handle(update.message());
        verify(help, never()).handle(any(Message.class));
        verify(unknown, never()).handle(any(Message.class));
    }

    @Test
    void helpCommand_dispatchesToHelpHandler() {
        CommandHandler start = mock(CommandHandler.class);
        CommandHandler help = mock(CommandHandler.class);
        UnknownCommandHandler unknown = mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = mock(DialogHandler.class);
        BotMetrics metrics = mock(BotMetrics.class);

        when(start.supports("/help")).thenReturn(false);
        when(help.supports("/help")).thenReturn(true);
        when(dialogHandler.handle(any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler, metrics);

        Update update = updateWithText("/help");
        dispatcher.dispatch(update);

        verify(help).handle(update.message());
        verify(start, never()).handle(any(Message.class));
        verify(unknown, never()).handle(any(Message.class));
    }

    @Test
    void unknownCommand_dispatchesToUnknownHandler() {
        CommandHandler start = mock(CommandHandler.class);
        CommandHandler help = mock(CommandHandler.class);
        UnknownCommandHandler unknown = mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = mock(DialogHandler.class);
        BotMetrics metrics = mock(BotMetrics.class);

        when(start.supports("/abracadabra")).thenReturn(false);
        when(help.supports("/abracadabra")).thenReturn(false);
        when(dialogHandler.handle(any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler, metrics);

        Update update = updateWithText("/abracadabra");
        dispatcher.dispatch(update);

        verify(unknown).handle(update.message());
        verify(metrics).incCommandRequest("unknown");
        verify(start, never()).handle(any(Message.class));
        verify(help, never()).handle(any(Message.class));
    }

    @Test
    void ignoresNullMessageOrText() {
        CommandHandler start = mock(CommandHandler.class);
        UnknownCommandHandler unknown = mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = mock(DialogHandler.class);
        BotMetrics metrics = mock(BotMetrics.class);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start), unknown, dialogHandler, metrics);

        Update noMessage = mock(Update.class);
        when(noMessage.message()).thenReturn(null);

        dispatcher.dispatch(noMessage);

        verify(start, never()).handle(any(Message.class));
        verify(unknown, never()).handle(any(Message.class));
        verify(dialogHandler, never()).handle(any(Message.class));

        Update noText = mock(Update.class);
        Message message = mock(Message.class);
        when(noText.message()).thenReturn(message);
        when(message.text()).thenReturn(null);

        dispatcher.dispatch(noText);

        verify(start, never()).handle(any(Message.class));
        verify(unknown, never()).handle(any(Message.class));
        verify(dialogHandler, never()).handle(any(Message.class));
    }

    @Test
    void dialogHandler_interceptsMessage_commandHandlerNotCalled() {
        CommandHandler start = mock(CommandHandler.class);
        UnknownCommandHandler unknown = mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = mock(DialogHandler.class);
        BotMetrics metrics = mock(BotMetrics.class);

        when(dialogHandler.handle(any())).thenReturn(true);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start), unknown, dialogHandler, metrics);

        Update update = updateWithText("/start");
        dispatcher.dispatch(update);

        verify(start, never()).handle(any(Message.class));
        verify(unknown, never()).handle(any(Message.class));
    }

    private static Update updateWithText(String text) {
        Update update = mock(Update.class);
        Message message = mock(Message.class);
        Chat chat = mock(Chat.class);

        when(update.message()).thenReturn(message);
        when(message.text()).thenReturn(text);
        when(message.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(1L);

        return update;
    }
}
