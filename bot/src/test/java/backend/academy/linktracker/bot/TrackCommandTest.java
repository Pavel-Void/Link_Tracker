package backend.academy.linktracker.bot;

import backend.academy.linktracker.bot.client.ScrapperClient;
import backend.academy.linktracker.bot.dto.AddLinkRequest;
import backend.academy.linktracker.bot.dto.LinkResponse;
import backend.academy.linktracker.bot.telegram.state.UserState;
import backend.academy.linktracker.bot.telegram.state.UserStateStorage;
import backend.academy.linktracker.bot.telegram.tracking.DialogHandler;
import backend.academy.linktracker.bot.telegram.tracking.TrackCommandHandler;
import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TrackCommandTest {

    @Mock
    private TelegramBot telegramBot;

    @Mock
    private ScrapperClient scrapperClient;

    private UserStateStorage stateStorage;
    private TrackCommandHandler trackHandler;
    private DialogHandler dialogHandler;

    @BeforeEach
    void setUp() {
        stateStorage = new UserStateStorage();
        trackHandler = new TrackCommandHandler(telegramBot, stateStorage);
        dialogHandler = new DialogHandler(telegramBot, stateStorage, scrapperClient);
    }

    private Message mockMessage(long chatId, String text) {
        Message message = mock(Message.class);
        Chat chat = mock(Chat.class);
        when(message.chat()).thenReturn(chat);
        when(chat.id()).thenReturn(chatId);
        when(message.text()).thenReturn(text);
        return message;
    }


    @Test
    @DisplayName("/track с корректной ссылкой и тегами → данные сохранены, пользователь уведомлён")
    void track_validLink_withTags_savesLinkAndNotifies() {
        long chatId = 1L;
        String url = "https://github.com/user/repo";
        List<String> tags = List.of("java", "backend");

        when(scrapperClient.addLink(eq(chatId), any()))
            .thenReturn(new LinkResponse(1L, url, tags));

        // Шаг 1: /track → переходим в состояние ожидания ссылки
        trackHandler.handle(mockMessage(chatId, "/track"));
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.AWAITING_LINK);

        // Шаг 2: отправляем ссылку → переходим в состояние ожидания тегов
        dialogHandler.handle(mockMessage(chatId, url));
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.AWAITING_TAGS);

        // Шаг 3: отправляем теги → ссылка добавляется, состояние сбрасывается
        dialogHandler.handle(mockMessage(chatId, "java, backend"));
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.IDLE);

        // Проверяем, что ScrapperClient был вызван с правильными параметрами
        ArgumentCaptor<AddLinkRequest> captor = ArgumentCaptor.forClass(AddLinkRequest.class);
        verify(scrapperClient).addLink(eq(chatId), captor.capture());
        assertThat(captor.getValue().link()).isEqualTo(url);
        assertThat(captor.getValue().tags()).containsExactlyInAnyOrder("java", "backend");

        // Проверяем, что бот уведомил пользователя об успехе
        ArgumentCaptor<SendMessage> msgCaptor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot, atLeastOnce()).execute(msgCaptor.capture());
        boolean hasSuccessMsg = msgCaptor.getAllValues().stream()
            .anyMatch(m -> m.getParameters().get("text").toString().contains("добавлена в отслеживание"));
        assertThat(hasSuccessMsg).isTrue();
    }

    @Test
    @DisplayName("/track с корректной ссылкой и пропуском тегов (/skip) → ссылка сохранена без тегов")
    void track_validLink_skipTags_savesLinkWithoutTags() {
        long chatId = 2L;
        String url = "https://github.com/user/repo2";

        when(scrapperClient.addLink(eq(chatId), any()))
            .thenReturn(new LinkResponse(2L, url, List.of()));

        trackHandler.handle(mockMessage(chatId, "/track"));
        dialogHandler.handle(mockMessage(chatId, url));
        dialogHandler.handle(mockMessage(chatId, "/skip"));

        ArgumentCaptor<AddLinkRequest> captor = ArgumentCaptor.forClass(AddLinkRequest.class);
        verify(scrapperClient).addLink(eq(chatId), captor.capture());
        assertThat(captor.getValue().link()).isEqualTo(url);
        assertThat(captor.getValue().tags()).isEmpty();

        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.IDLE);
    }

    @Test
    @DisplayName("/track с некорректной ссылкой → бот уведомляет об ошибке")
    void track_invalidLink_scrapper400_notifiesUser() {
        long chatId = 3L;
        String invalidUrl = "tbank://github.com/user/repo";

        when(scrapperClient.addLink(anyLong(), any()))
            .thenThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST, "Invalid URL"));

        trackHandler.handle(mockMessage(chatId, "/track"));
        dialogHandler.handle(mockMessage(chatId, invalidUrl));
        dialogHandler.handle(mockMessage(chatId, "/skip"));

        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.IDLE);

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot, atLeastOnce()).execute(captor.capture());
        boolean hasErrorMsg = captor.getAllValues().stream()
            .anyMatch(m -> m.getParameters().get("text").toString()
                .contains("Произошла ошибка при добавлении ссылки"));
        assertThat(hasErrorMsg).isTrue();
    }

    @Test
    @DisplayName("/track с дублирующей ссылкой (409 Conflict) → бот уведомляет, что уже подписан")
    void track_duplicateLink_notifiesAlreadyTracked() {
        long chatId = 4L;
        String url = "https://github.com/user/repo";

        // Scrapper возвращает 409 Conflict при попытке добавить дублирующую ссылку
        when(scrapperClient.addLink(anyLong(), any()))
            .thenThrow(HttpClientErrorException.Conflict.create(
                HttpStatus.CONFLICT, "Conflict", null, null, null));

        trackHandler.handle(mockMessage(chatId, "/track"));
        dialogHandler.handle(mockMessage(chatId, url));
        dialogHandler.handle(mockMessage(chatId, "/skip"));

        // После обработки состояние сброшено
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.IDLE);

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot, atLeastOnce()).execute(captor.capture());
        boolean hasDuplicateMsg = captor.getAllValues().stream()
            .anyMatch(m -> m.getParameters().get("text").toString()
                .contains("уже отслеживается"));
        assertThat(hasDuplicateMsg).isTrue();
    }

    @Test
    @DisplayName("/track отменяется командой /cancel → состояние сброшено")
    void track_cancelMidway_clearsState() {
        long chatId = 5L;

        trackHandler.handle(mockMessage(chatId, "/track"));
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.AWAITING_LINK);

        dialogHandler.handle(mockMessage(chatId, "/cancel"));
        assertThat(stateStorage.getState(chatId)).isEqualTo(UserState.IDLE);

        // ScrapperClient не должен был вызываться
        verify(scrapperClient, never()).addLink(anyLong(), any());
    }
}
