package backend.academy.linktracker.bot;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import backend.academy.linktracker.bot.telegram.CommandDispatcher;
import backend.academy.linktracker.bot.telegram.CommandHandler;
import backend.academy.linktracker.bot.telegram.UnknownCommandHandler;
import backend.academy.linktracker.bot.telegram.tracking.DialogHandler;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.model.Update;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class CommandDispatcherTest {

    @Test
    void startCommand_dispatchesToStartHandler() {
        CommandHandler start = Mockito.mock(CommandHandler.class);
        CommandHandler help = Mockito.mock(CommandHandler.class);
        UnknownCommandHandler unknown = Mockito.mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = Mockito.mock(DialogHandler.class);

        when(start.supports("/start")).thenReturn(true);
        when(help.supports("/start")).thenReturn(false);
        when(dialogHandler.handle(Mockito.any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler);

        Update update = updateWithText("/start");
        dispatcher.dispatch(update);

        verify(start).handle(update.message());
        verify(help, never()).handle(Mockito.any(Message.class));
        verify(unknown, never()).handle(Mockito.any(Message.class));
    }

    @Test
    void helpCommand_dispatchesToHelpHandler() {
        CommandHandler start = Mockito.mock(CommandHandler.class);
        CommandHandler help = Mockito.mock(CommandHandler.class);
        UnknownCommandHandler unknown = Mockito.mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = Mockito.mock(DialogHandler.class);

        when(start.supports("/help")).thenReturn(false);
        when(help.supports("/help")).thenReturn(true);
        when(dialogHandler.handle(Mockito.any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler);

        Update update = updateWithText("/help");
        dispatcher.dispatch(update);

        verify(help).handle(update.message());
        verify(start, never()).handle(Mockito.any(Message.class));
        verify(unknown, never()).handle(Mockito.any(Message.class));
    }

    @Test
    void unknownCommand_dispatchesToUnknownHandler() {
        CommandHandler start = Mockito.mock(CommandHandler.class);
        CommandHandler help = Mockito.mock(CommandHandler.class);
        UnknownCommandHandler unknown = Mockito.mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = Mockito.mock(DialogHandler.class);

        when(start.supports("/abracadabra")).thenReturn(false);
        when(help.supports("/abracadabra")).thenReturn(false);
        when(dialogHandler.handle(Mockito.any())).thenReturn(false);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start, help), unknown, dialogHandler);

        Update update = updateWithText("/abracadabra");
        dispatcher.dispatch(update);

        verify(unknown).handle(update.message());
        verify(start, never()).handle(Mockito.any(Message.class));
        verify(help, never()).handle(Mockito.any(Message.class));
    }

    @Test
    void ignoresNullMessageOrText() {
        CommandHandler start = Mockito.mock(CommandHandler.class);
        UnknownCommandHandler unknown = Mockito.mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = Mockito.mock(DialogHandler.class);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start), unknown, dialogHandler);

        Update noMessage = Mockito.mock(Update.class);
        when(noMessage.message()).thenReturn(null);

        dispatcher.dispatch(noMessage);

        verify(start, never()).handle(Mockito.any(Message.class));
        verify(unknown, never()).handle(Mockito.any(Message.class));
        verify(dialogHandler, never()).handle(Mockito.any(Message.class));

        Update noText = Mockito.mock(Update.class);
        Message message = Mockito.mock(Message.class);
        when(noText.message()).thenReturn(message);
        when(message.text()).thenReturn(null);

        dispatcher.dispatch(noText);

        verify(start, never()).handle(Mockito.any(Message.class));
        verify(unknown, never()).handle(Mockito.any(Message.class));
        verify(dialogHandler, never()).handle(Mockito.any(Message.class));
    }

    @Test
    void dialogHandler_interceptsMessage_commandHandlerNotCalled() {
        CommandHandler start = Mockito.mock(CommandHandler.class);
        UnknownCommandHandler unknown = Mockito.mock(UnknownCommandHandler.class);
        DialogHandler dialogHandler = Mockito.mock(DialogHandler.class);

        when(dialogHandler.handle(Mockito.any())).thenReturn(true);

        CommandDispatcher dispatcher = new CommandDispatcher(List.of(start), unknown, dialogHandler);

        Update update = updateWithText("/start");
        dispatcher.dispatch(update);

        verify(start, never()).handle(Mockito.any(Message.class));
        verify(unknown, never()).handle(Mockito.any(Message.class));
    }

    private static Update updateWithText(String text) {
        Update update = Mockito.mock(Update.class);
        Message message = Mockito.mock(Message.class);
        Chat chat = Mockito.mock(Chat.class);

        when(update.message()).thenReturn(message);
        when(message.text()).thenReturn(text);
        when(message.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(1L);

        return update;
    }
}
