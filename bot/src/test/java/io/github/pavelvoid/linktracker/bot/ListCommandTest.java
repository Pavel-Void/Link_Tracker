package io.github.pavelvoid.linktracker.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pengrad.telegrambot.TelegramBot;
import com.pengrad.telegrambot.model.Chat;
import com.pengrad.telegrambot.model.Message;
import com.pengrad.telegrambot.request.SendMessage;
import io.github.pavelvoid.linktracker.bot.client.ScrapperClient;
import io.github.pavelvoid.linktracker.bot.dto.LinkResponse;
import io.github.pavelvoid.linktracker.bot.dto.ListLinksResponse;
import io.github.pavelvoid.linktracker.bot.telegram.tracking.ListCommandHandler;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ListCommandTest {

    @Mock
    private TelegramBot telegramBot;

    @Mock
    private ScrapperClient scrapperClient;

    private ListCommandHandler listHandler;

    @Test
    void splitsLongMessagesWithoutBreakingUnicode() {
        String text = "a".repeat(4095) + "🚀" + "b".repeat(4096);
        var parts = io.github.pavelvoid.linktracker.bot.telegram.TelegramText.split(text);
        assertThat(String.join("", parts)).isEqualTo(text);
        assertThat(parts)
                .allMatch(part -> part.length() <= 4096 && !Character.isHighSurrogate(part.charAt(part.length() - 1)));
    }

    @BeforeEach
    void setUp() {
        listHandler = new ListCommandHandler(telegramBot, scrapperClient);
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
    @DisplayName("/list — есть активные подписки → бот присылает список")
    void list_hasLinks_returnsFormattedList() {
        long chatId = 10L;
        when(scrapperClient.getLinks(chatId, null, 0))
                .thenReturn(new ListLinksResponse(
                        List.of(
                                new LinkResponse(1L, "https://github.com/user/repo", List.of("java")),
                                new LinkResponse(2L, "https://stackoverflow.com/questions/12345", List.of())),
                        2));

        listHandler.handle(mockMessage(chatId, "/list"));

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());
        String text = captor.getValue().getParameters().get("text").toString();

        assertThat(text)
                .contains("https://github.com/user/repo")
                .contains("https://stackoverflow.com/questions/12345")
                .contains("[java]");
    }

    @Test
    @DisplayName("/list — нет активных подписок → бот сообщает об этом")
    void list_noLinks_returnsEmptyMessage() {
        long chatId = 11L;
        when(scrapperClient.getLinks(chatId, null, 0)).thenReturn(new ListLinksResponse(List.of(), 0));

        listHandler.handle(mockMessage(chatId, "/list"));

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());
        String text = captor.getValue().getParameters().get("text").toString();

        assertThat(text).contains("нет отслеживаемых ссылок");
    }

    @Test
    @DisplayName("/list — null ответ от Scrapper → бот сообщает об отсутствии ссылок")
    void list_nullResponse_returnsEmptyMessage() {
        long chatId = 12L;
        when(scrapperClient.getLinks(chatId, null, 0)).thenReturn(null);

        listHandler.handle(mockMessage(chatId, "/list"));

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());
        String text = captor.getValue().getParameters().get("text").toString();

        assertThat(text).contains("нет отслеживаемых ссылок");
    }

    @Test
    @DisplayName("/list <tag> — есть подписки с нужным тегом → бот присылает отфильтрованный список")
    void list_withTagFilter_returnsOnlyMatchingLinks() {
        long chatId = 13L;
        when(scrapperClient.getLinks(chatId, "java", 0))
                .thenReturn(new ListLinksResponse(
                        List.of(
                                new LinkResponse(1L, "https://github.com/user/repo", List.of("java")),
                                new LinkResponse(3L, "https://github.com/user/repo3", List.of("java", "spring"))),
                        2));

        listHandler.handle(mockMessage(chatId, "/list java"));

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());
        String text = captor.getValue().getParameters().get("text").toString();

        assertThat(text)
                .contains("https://github.com/user/repo")
                .contains("https://github.com/user/repo3")
                .doesNotContain("https://github.com/user/repo2");
    }

    @Test
    @DisplayName("/list <tag> — нет ссылок с данным тегом → бот сообщает об отсутствии")
    void list_withTagFilter_noMatchingLinks_notifiesUser() {
        long chatId = 14L;
        when(scrapperClient.getLinks(chatId, "python", 0)).thenReturn(new ListLinksResponse(List.of(), 0));

        listHandler.handle(mockMessage(chatId, "/list python"));

        ArgumentCaptor<SendMessage> captor = ArgumentCaptor.forClass(SendMessage.class);
        verify(telegramBot).execute(captor.capture());
        String text = captor.getValue().getParameters().get("text").toString();

        assertThat(text).contains("python").doesNotContain("https://github.com/user/repo");
    }

    @Test
    void listRetriesWhenScrapperIsUnavailable() {
        long chatId = 15L;
        when(scrapperClient.getLinks(chatId, null, 0)).thenThrow(new RuntimeException("Scrapper unavailable"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> listHandler.handle(mockMessage(chatId, "/list")))
                .hasMessage("Scrapper unavailable");
    }
}
